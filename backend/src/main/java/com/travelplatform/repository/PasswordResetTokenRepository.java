package com.travelplatform.repository;

import com.travelplatform.entity.PasswordResetToken;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.Optional;

@Repository
public interface PasswordResetTokenRepository extends JpaRepository<PasswordResetToken, Long> {

    Optional<PasswordResetToken> findByTokenHash(String tokenHash);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("delete from PasswordResetToken t where t.userId = :userId")
    int deleteByUser(@Param("userId") Long userId);

    /** Marks any previous unused tokens for the user as used when a newer reset is requested. */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("UPDATE PasswordResetToken t SET t.usedAt = :now WHERE t.userId = :userId AND t.usedAt IS NULL")
    int invalidateUnusedForUser(@Param("userId") Long userId, @Param("now") Instant now);

    /**
     * Atomically marks a valid, unexpired, unused token as used.
     * Returns 1 when claimed by this call, or 0 if missing, expired, or already used.
     */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("""
            UPDATE PasswordResetToken t
               SET t.usedAt = :now
             WHERE t.tokenHash = :tokenHash
               AND t.usedAt IS NULL
               AND t.expiresAt > :now
            """)
    int claimValidToken(@Param("tokenHash") String tokenHash, @Param("now") Instant now);
}
