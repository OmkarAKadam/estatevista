package com.estatevista.admin.repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import com.estatevista.admin.entity.OwnerAuthorization;
import com.estatevista.user.entity.AccountStatus;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/**
 * Persistence access for database-backed owner capability grants.
 */
public interface OwnerAuthorizationRepository extends JpaRepository<OwnerAuthorization, UUID> {

    Optional<OwnerAuthorization> findByUserId(UUID userId);

    boolean existsByUserIdAndRevokedAtIsNull(UUID userId);

    long countByRevokedAtIsNull();

    /**
     * Counts grants that are currently usable: the grant is not revoked, the
     * account is {@code ACTIVE}, and its exact role is {@code ADMIN}. This is
     * the authoritative final-owner guard and is evaluated inside the same
     * privileged-mutation transaction.
     */
    @Query("""
            select count(authorization)
            from OwnerAuthorization authorization
            join authorization.user user
            join user.role role
            where authorization.revokedAt is null
              and user.accountStatus = :status
              and role.name = :roleName
            """)
    long countUsableOwners(
            @Param("status") AccountStatus status,
            @Param("roleName") String roleName);

    @Query("""
            select authorization.user.id
            from OwnerAuthorization authorization
            where authorization.revokedAt is null
            """)
    List<UUID> findActiveOwnerUserIds();

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select authorization from OwnerAuthorization authorization where authorization.user.id = :userId")
    Optional<OwnerAuthorization> findByUserIdForUpdate(@Param("userId") UUID userId);
}
