package com.busmate.user.token;

import com.busmate.user.domain.RefreshToken;
import com.busmate.user.repository.RefreshTokenRepository;
import com.busmate.user.token.RefreshTokenException.Reason;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Instant;
import java.util.Base64;
import java.util.UUID;
import java.util.regex.Pattern;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Refresh tokens (docs/api/user-service.md, section 2). A token is 32 random bytes,
 * base64url without padding (43 characters). Only its SHA-256 hash is stored.
 * Each token is used once: rotating revokes it and issues the next one. Presenting
 * a token that is already revoked is treated as theft and revokes every token of
 * that user, with one exception: a token that was rotated less than the grace window
 * ago gets a new token and nothing is revoked (ADR 0009). The browser can lose the
 * answer of a rotation, for example when the page is reloaded at that moment, and then
 * presents the old token again. This class knows nothing about accounts; whether an
 * account is still active is checked by the caller.
 */
@Service
public class RefreshTokenService {

    private static final SecureRandom RANDOM = new SecureRandom();
    private static final Pattern FORMAT = Pattern.compile("^[A-Za-z0-9_-]{43}$");

    private final RefreshTokenRepository repository;
    private final RefreshTokenProperties properties;
    private final Clock clock;

    public RefreshTokenService(RefreshTokenRepository repository, RefreshTokenProperties properties, Clock clock) {
        this.repository = repository;
        this.properties = properties;
        this.clock = clock;
    }

    /** Makes a new token for the user. The value goes into the cookie and is not stored. */
    @Transactional
    public IssuedToken issue(UUID userId) {
        String value = newValue();
        Instant expiresAt = clock.instant().plus(properties.ttl());
        repository.save(new RefreshToken(userId, hash(value), expiresAt));
        return new IssuedToken(value, expiresAt);
    }

    /**
     * Swaps a valid token for a new one. noRollbackFor matters: when a reused token
     * revokes everything and then throws, that revocation must still be committed.
     */
    @Transactional(noRollbackFor = RefreshTokenException.class)
    public Rotation rotate(String presented) {
        byte[] hash = hashOrReject(presented);
        RefreshToken stored = repository.findByTokenHash(hash)
                .orElseThrow(() -> new RefreshTokenException(Reason.UNKNOWN));
        Instant now = clock.instant();
        if (stored.getRevokedAt() != null) {
            return retryOrTheft(stored, stored.getRevokedAt(), stored.getRevokeReason(), now);
        }
        if (!stored.getExpiresAt().isAfter(now)) {
            throw new RefreshTokenException(Reason.EXPIRED);
        }
        if (repository.revokeIfActive(stored.getId(), now, RevokeReason.ROTATED.name()) != 1) {
            // Another request used this token between our read and our update. That request
            // has committed by now, so read what it wrote from the database.
            RefreshTokenRepository.Revocation revocation = repository.findRevocationByTokenHash(hash)
                    .orElseThrow(() -> new RefreshTokenException(Reason.UNKNOWN));
            return retryOrTheft(stored, revocation.getRevokedAt(), revocation.getRevokeReason(), now);
        }
        return new Rotation(stored.getUserId(), issue(stored.getUserId()));
    }

    /** Logout. Never fails: a missing, malformed or unknown token is ignored. */
    @Transactional
    public void revoke(String presented) {
        if (presented == null || !FORMAT.matcher(presented).matches()) {
            return;
        }
        repository.findByTokenHash(hash(presented))
                .ifPresent(token -> repository.revokeIfActive(token.getId(), clock.instant(), RevokeReason.LOGOUT.name()));
    }

    /** For a password change or a disabled account. */
    @Transactional
    public void revokeAll(UUID userId, RevokeReason reason) {
        repository.revokeAllForUser(userId, clock.instant(), reason.name());
    }

    /**
     * A token that was rotated less than the grace window ago, and has not expired, gets
     * a new token. Nothing is revoked. Any other revoked token counts as stolen: tokens
     * revoked by logout, a password change or a disabled account never get this retry,
     * and neither do tokens revoked before the reason was recorded.
     */
    private Rotation retryOrTheft(RefreshToken stored, Instant revokedAt, String reason, Instant now) {
        boolean rotatedJustNow = RevokeReason.ROTATED.name().equals(reason)
                && revokedAt != null
                && revokedAt.plus(properties.graceWindow()).isAfter(now);
        if (rotatedJustNow && stored.getExpiresAt().isAfter(now)) {
            return new Rotation(stored.getUserId(), issue(stored.getUserId()));
        }
        throw reuse(stored.getUserId(), now);
    }

    private RefreshTokenException reuse(UUID userId, Instant now) {
        repository.revokeAllForUser(userId, now, RevokeReason.THEFT.name());
        return new RefreshTokenException(Reason.REUSED);
    }

    private static byte[] hashOrReject(String presented) {
        if (presented == null || !FORMAT.matcher(presented).matches()) {
            throw new RefreshTokenException(Reason.MALFORMED);
        }
        return hash(presented);
    }

    private static byte[] hash(String value) {
        try {
            return MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8));
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("SHA-256 is not available", e);
        }
    }

    private static String newValue() {
        byte[] bytes = new byte[32];
        RANDOM.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    /** Why a token was revoked. Stored in refresh_tokens.revoke_reason. */
    public enum RevokeReason { ROTATED, LOGOUT, PASSWORD_CHANGED, DISABLED, THEFT }

    /** A new token and its expiry. toString hides the value. */
    public record IssuedToken(String value, Instant expiresAt) {

        @Override
        public String toString() {
            return "IssuedToken[expiresAt=" + expiresAt + "]";
        }
    }

    /** The result of a rotation: whose token it was, and the token that replaces it. */
    public record Rotation(UUID userId, IssuedToken token) {
    }
}
