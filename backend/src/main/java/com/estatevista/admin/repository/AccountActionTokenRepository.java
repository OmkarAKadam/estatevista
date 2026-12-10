package com.estatevista.admin.repository;

import java.util.Optional;

import com.estatevista.admin.entity.AccountActionPurpose;
import com.estatevista.admin.entity.AccountActionToken;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/**
 * Persistence access for one-time account action tokens.
 */
public interface AccountActionTokenRepository
        extends JpaRepository<AccountActionToken, java.util.UUID> {

    /**
     * Locks one token row by its SHA-256 hash so concurrent redemptions cannot
     * both observe an unused token.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            select token
            from AccountActionToken token
            join fetch token.user user
            join fetch user.role
            where token.tokenHash = :tokenHash
            """)
    Optional<AccountActionToken> findByTokenHashForUpdate(@Param("tokenHash") String tokenHash);

    @Query("select t.user.id from AccountActionToken t where t.tokenHash = :hash and t.purpose = :purpose")
    Optional<java.util.UUID> findTarget(@Param("hash") String hash, @Param("purpose") AccountActionPurpose purpose);

    boolean existsByUserIdAndPurposeAndCreatedAtAfter(java.util.UUID userId, AccountActionPurpose purpose,
            java.time.Instant cutoff);

    boolean existsByUserIdAndPurposeAndUsedAtIsNotNull(java.util.UUID userId, AccountActionPurpose purpose);

    boolean existsByUserIdAndPurpose(java.util.UUID userId, AccountActionPurpose purpose);

    @org.springframework.data.jpa.repository.Modifying
    @Query("""
            update AccountActionToken token set token.revokedAt = :now
            where token.user.id = :userId and token.purpose = :purpose
                and token.usedAt is null and token.revokedAt is null
            """)
    void revokeOutstanding(@Param("userId") java.util.UUID userId,
            @Param("purpose") AccountActionPurpose purpose,
            @Param("now") java.time.Instant now);
}
