package com.busmate.user.token;

import static org.assertj.core.api.Assertions.assertThat;

import com.busmate.user.domain.RefreshToken;
import com.busmate.user.domain.Role;
import com.busmate.user.domain.User;
import com.busmate.user.repository.RefreshTokenRepository;
import com.busmate.user.repository.UserRepository;
import com.busmate.user.token.RefreshTokenException.Reason;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

/**
 * These tests are deliberately not @Transactional: rotation, theft handling and the
 * race between two requests only mean something when the transactions really commit.
 * Each test removes the rows it created.
 */
@SpringBootTest
class RefreshTokenServiceTests {

    /** 43 characters of base64url that no test ever stores. */
    private static final String WELL_FORMED_UNKNOWN = Base64.getUrlEncoder().withoutPadding().encodeToString(new byte[32]);

    @Autowired
    private RefreshTokenService service;

    @Autowired
    private RefreshTokenProperties properties;

    @Autowired
    private RefreshTokenRepository tokens;

    @Autowired
    private UserRepository users;

    private final List<UUID> createdUsers = new ArrayList<>();

    @AfterEach
    void cleanUp() {
        for (UUID userId : createdUsers) {
            tokens.deleteAll(tokens.findAll().stream().filter(t -> t.getUserId().equals(userId)).toList());
            users.deleteById(userId);
        }
        createdUsers.clear();
    }

    private UUID newUser() {
        String phone = String.format("+88017%08d", ThreadLocalRandom.current().nextInt(100_000_000));
        User user = users.saveAndFlush(new User(Role.PASSENGER, "Test Passenger", phone, null, "x".repeat(60), null));
        createdUsers.add(user.getId());
        return user.getId();
    }

    private List<RefreshToken> activeTokens(UUID userId) {
        return tokens.findByUserIdAndRevokedAtIsNull(userId);
    }

    private static Reason reasonOf(Runnable action) {
        try {
            action.run();
        } catch (RefreshTokenException e) {
            return e.reason();
        }
        throw new AssertionError("expected a RefreshTokenException");
    }

    @Test
    void issueStoresOnlyTheHashOfA43CharacterValue() {
        UUID userId = newUser();

        RefreshTokenService.IssuedToken token = service.issue(userId);

        assertThat(token.value().length()).isEqualTo(43);
        List<RefreshToken> stored = activeTokens(userId);
        assertThat(stored.size()).isEqualTo(1);
        assertThat(stored.get(0).getTokenHash().length).isEqualTo(32);
        assertThat(token.expiresAt().isAfter(Instant.now().plus(properties.ttl()).minusSeconds(60))).isTrue();
    }

    @Test
    void rotateGivesANewTokenAndRetiresTheOldOne() {
        UUID userId = newUser();
        RefreshTokenService.IssuedToken first = service.issue(userId);

        RefreshTokenService.Rotation rotation = service.rotate(first.value());

        assertThat(rotation.userId()).isEqualTo(userId);
        assertThat(rotation.token().value()).isNotEqualTo(first.value());
        assertThat(activeTokens(userId).size()).isEqualTo(1);
    }

    @Test
    void usingARotatedTokenAgainAfterTheWindowRevokesEveryTokenOfThatUser() {
        UUID userId = newUser();
        UUID bystander = newUser();
        service.issue(bystander);
        RefreshTokenService.IssuedToken first = service.issue(userId);
        RefreshTokenService.IssuedToken second = service.rotate(first.value()).token();
        RefreshTokenService afterTheWindow = new RefreshTokenService(tokens, properties,
                Clock.offset(Clock.systemUTC(), properties.graceWindow().plusSeconds(1)));

        assertThat(reasonOf(() -> afterTheWindow.rotate(first.value()))).isEqualTo(Reason.REUSED);

        assertThat(activeTokens(userId).size()).isEqualTo(0);
        assertThat(reasonOf(() -> service.rotate(second.value()))).isEqualTo(Reason.REUSED);
        assertThat(activeTokens(bystander).size()).isEqualTo(1);
    }

    @Test
    void anUnknownTokenIsRejected() {
        assertThat(reasonOf(() -> service.rotate(WELL_FORMED_UNKNOWN))).isEqualTo(Reason.UNKNOWN);
    }

    @Test
    void malformedInputIsRejectedBeforeAnyLookup() {
        assertThat(reasonOf(() -> service.rotate(null))).isEqualTo(Reason.MALFORMED);
        assertThat(reasonOf(() -> service.rotate(""))).isEqualTo(Reason.MALFORMED);
        assertThat(reasonOf(() -> service.rotate("short"))).isEqualTo(Reason.MALFORMED);
        assertThat(reasonOf(() -> service.rotate("!".repeat(43)))).isEqualTo(Reason.MALFORMED);
    }

    @Test
    void anExpiredTokenIsRejectedWithoutRevokingAnything() {
        UUID userId = newUser();
        RefreshTokenService.IssuedToken token = service.issue(userId);
        RefreshTokenService later = new RefreshTokenService(tokens, properties,
                Clock.offset(Clock.systemUTC(), Duration.ofDays(8)));

        assertThat(reasonOf(() -> later.rotate(token.value()))).isEqualTo(Reason.EXPIRED);
        assertThat(activeTokens(userId).size()).isEqualTo(1);
    }

    @Test
    void revokeRetiresATokenAndNeverFails() {
        UUID userId = newUser();
        RefreshTokenService.IssuedToken token = service.issue(userId);

        service.revoke(token.value());
        service.revoke(null);
        service.revoke("not a token");
        service.revoke(WELL_FORMED_UNKNOWN);

        assertThat(activeTokens(userId).size()).isEqualTo(0);
    }

    @Test
    void revokeAllRetiresEveryTokenOfTheUser() {
        UUID userId = newUser();
        service.issue(userId);
        service.issue(userId);
        service.issue(userId);

        service.revokeAll(userId, RefreshTokenService.RevokeReason.PASSWORD_CHANGED);

        assertThat(activeTokens(userId).size()).isEqualTo(0);
    }

    @Test
    void aRotatedTokenUsedAgainInsideTheWindowGetsANewTokenAndRevokesNothing() throws Exception {
        UUID userId = newUser();
        RefreshTokenService.IssuedToken first = service.issue(userId);
        RefreshTokenService.IssuedToken second = service.rotate(first.value()).token();

        RefreshTokenService.Rotation retry = service.rotate(first.value());

        assertThat(retry.userId()).isEqualTo(userId);
        assertThat(retry.token().value()).isNotEqualTo(second.value());
        assertThat(activeTokens(userId).size()).isEqualTo(2);
        assertThat(reasonRecorded(first.value())).isEqualTo("ROTATED");
    }

    @Test
    void everyRevocationRecordsItsReason() throws Exception {
        UUID userId = newUser();
        String rotated = service.issue(userId).value();
        service.rotate(rotated);
        String loggedOut = service.issue(userId).value();
        service.revoke(loggedOut);
        String changed = service.issue(userId).value();
        service.revokeAll(userId, RefreshTokenService.RevokeReason.PASSWORD_CHANGED);

        assertThat(reasonRecorded(rotated)).isEqualTo("ROTATED");
        assertThat(reasonRecorded(loggedOut)).isEqualTo("LOGOUT");
        assertThat(reasonRecorded(changed)).isEqualTo("PASSWORD_CHANGED");
    }

    @Test
    void aTokenRevokedByLogoutIsTheftEvenInsideTheWindow() {
        UUID userId = newUser();
        RefreshTokenService.IssuedToken loggedOut = service.issue(userId);
        service.issue(userId);
        service.revoke(loggedOut.value());

        assertThat(reasonOf(() -> service.rotate(loggedOut.value()))).isEqualTo(Reason.REUSED);
        assertThat(activeTokens(userId).size()).isEqualTo(0);
    }

    @Test
    void aTokenRevokedByAPasswordChangeIsTheftEvenInsideTheWindow() {
        UUID userId = newUser();
        RefreshTokenService.IssuedToken token = service.issue(userId);
        service.revokeAll(userId, RefreshTokenService.RevokeReason.PASSWORD_CHANGED);

        assertThat(reasonOf(() -> service.rotate(token.value()))).isEqualTo(Reason.REUSED);
    }

    @Test
    void aWindowOfZeroSwitchesTheRetryOff() {
        UUID userId = newUser();
        RefreshTokenService strict = new RefreshTokenService(tokens,
                new RefreshTokenProperties(properties.ttl(), Duration.ZERO), Clock.systemUTC());
        RefreshTokenService.IssuedToken first = strict.issue(userId);
        strict.rotate(first.value());

        assertThat(reasonOf(() -> strict.rotate(first.value()))).isEqualTo(Reason.REUSED);
        assertThat(activeTokens(userId).size()).isEqualTo(0);
    }

    @Test
    void aTokenRevokedBeforeTheReasonWasRecordedIsTheft() throws Exception {
        UUID userId = newUser();
        RefreshTokenService.IssuedToken token = service.issue(userId);
        RefreshToken row = tokens.findByTokenHash(sha256(token.value())).orElseThrow();
        row.revoke(Instant.now());
        tokens.saveAndFlush(row);

        assertThat(reasonOf(() -> service.rotate(token.value()))).isEqualTo(Reason.REUSED);
    }

    @Test
    void aRotatedTokenThatHasExpiredGetsNoRetry() {
        UUID userId = newUser();
        RefreshTokenProperties longWindow = new RefreshTokenProperties(properties.ttl(), Duration.ofHours(1));
        RefreshTokenService nearTheEnd = new RefreshTokenService(tokens, longWindow,
                Clock.offset(Clock.systemUTC(), properties.ttl().minusMinutes(5)));
        RefreshTokenService afterTheEnd = new RefreshTokenService(tokens, longWindow,
                Clock.offset(Clock.systemUTC(), properties.ttl().plusMinutes(5)));
        RefreshTokenService.IssuedToken token = service.issue(userId);
        nearTheEnd.rotate(token.value());

        assertThat(reasonOf(() -> afterTheEnd.rotate(token.value()))).isEqualTo(Reason.REUSED);
    }

    private String reasonRecorded(String value) throws Exception {
        return tokens.findByTokenHash(sha256(value)).orElseThrow().getRevokeReason();
    }

    private static byte[] sha256(String value) throws Exception {
        return MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8));
    }

    @Test
    void whenTwoRequestsUseTheSameTokenBothGetANewOne() throws Exception {
        UUID userId = newUser();
        String value = service.issue(userId).value();
        CyclicBarrier barrier = new CyclicBarrier(2);
        Callable<Boolean> attempt = () -> {
            barrier.await(10, TimeUnit.SECONDS);
            try {
                service.rotate(value);
                return true;
            } catch (RefreshTokenException e) {
                return false;
            }
        };
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            Future<Boolean> first = pool.submit(attempt);
            Future<Boolean> second = pool.submit(attempt);
            int wins = (first.get(20, TimeUnit.SECONDS) ? 1 : 0) + (second.get(20, TimeUnit.SECONDS) ? 1 : 0);
            assertThat(wins).isEqualTo(2);
        } finally {
            pool.shutdownNow();
        }
        assertThat(activeTokens(userId).size()).isEqualTo(2);
    }
}
