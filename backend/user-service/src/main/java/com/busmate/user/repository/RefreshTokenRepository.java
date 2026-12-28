package com.busmate.user.repository;

import com.busmate.user.domain.RefreshToken;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

public interface RefreshTokenRepository extends JpaRepository<RefreshToken, UUID> {

    Optional<RefreshToken> findByTokenHash(byte[] tokenHash);

    List<RefreshToken> findByUserIdAndRevokedAtIsNull(UUID userId);

    /** When and why a token was revoked, read from the database and not from the persistence context. */
    Optional<Revocation> findRevocationByTokenHash(byte[] tokenHash);

    interface Revocation {
        Instant getRevokedAt();

        String getRevokeReason();
    }

    /** Revokes one token if it is still active. Returns 1 when it did, 0 when someone else was first. */
    @Transactional
    @Modifying
    @Query("update RefreshToken t set t.revokedAt = :now, t.revokeReason = :reason where t.id = :id and t.revokedAt is null")
    int revokeIfActive(@Param("id") UUID id, @Param("now") Instant now, @Param("reason") String reason);

    /** Revokes every active token of a user. Returns how many it revoked. */
    @Transactional
    @Modifying
    @Query("update RefreshToken t set t.revokedAt = :now, t.revokeReason = :reason where t.userId = :userId and t.revokedAt is null")
    int revokeAllForUser(@Param("userId") UUID userId, @Param("now") Instant now, @Param("reason") String reason);
}
