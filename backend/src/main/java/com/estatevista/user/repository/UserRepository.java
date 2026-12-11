package com.estatevista.user.repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import com.estatevista.dashboard.repository.AccountStatusCountProjection;
import com.estatevista.dashboard.repository.RoleCountProjection;
import com.estatevista.dashboard.repository.RoleStatusCountProjection;
import com.estatevista.user.entity.AccountStatus;
import com.estatevista.user.entity.User;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/**
 * Persistence access for registered accounts.
 */
public interface UserRepository extends JpaRepository<User, UUID> {
    @Query("select u.id from User u where u.role.name = :role and u.accountStatus = :status order by u.id")
    List<UUID> findIdsByRoleAndStatus(@Param("role") String role, @Param("status") AccountStatus status);

    /**
     * Case-insensitive account lookup by email. The database enforces
     * case-insensitive uniqueness (§5.2, §23.1 E); this lookup matches that
     * contract for authentication and account checks.
     */
    Optional<User> findByEmailIgnoreCase(String email);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select u from User u where lower(u.email) = lower(:email)")
    Optional<User> findByEmailForLogin(@Param("email") String email);

    @Query(value = """
            select count(*) from audit_logs
            where entity_type = 'USER' and entity_id = :userId
              and action in ('ACCOUNT_STATUS_CHANGED', 'ACCOUNT_ROLE_CHANGED',
                             'ACCOUNT_OWNER_CHANGED', 'OPERATOR_OWNER_GRANT',
                             'BUYER_PASSWORD_ESTABLISHED', 'BUYER_PASSWORD_RECOVERED')
            """, nativeQuery = true)
    long accountLifecycleRevision(@Param("userId") UUID userId);

    /** Serializes account-status-sensitive checks for transactional workflows. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select u from User u join fetch u.role where u.id = :id")
    Optional<User> findByIdForUpdate(@Param("id") UUID id);

    /**
     * Managed accounts only. Buyer accounts are deliberately excluded from the
     * Stage 8.4 owner-scoped account-management surface.
     */
    @org.springframework.data.jpa.repository.EntityGraph(attributePaths = "role")
    @Query("""
            select u from User u join u.role role
            where role.name in ('AGENT', 'ADMIN')
                and (:role is null or role.name = :role)
                and (:status is null or u.accountStatus = :status)
                and (locate(:search, lower(u.firstName)) > 0
                    or locate(:search, lower(u.lastName)) > 0
                    or locate(:search, lower(u.email)) > 0)
            order by u.createdAt desc, u.id desc
            """)
    org.springframework.data.domain.Page<User> findManagedAccounts(
            @Param("role") String role, @Param("status") AccountStatus status,
            @Param("search") String search, org.springframework.data.domain.Pageable pageable);

    @Query("""
            select u from User u
            join fetch u.role role
            where u.id = :id and role.name in ('AGENT', 'ADMIN')
            """)
    Optional<User> findManagedById(@Param("id") UUID id);

    @Query("""
            select count(u) from User u
            where u.role.name = :roleName and u.accountStatus = :status
            """)
    long countByRoleNameAndStatus(
            @Param("roleName") String roleName,
            @Param("status") AccountStatus status);

    /** Platform role/status aggregates for the administrator dashboard. */
    @Query("""
            select u.role.name as role, count(u) as count
            from User u
            group by u.role.name
            """)
    List<RoleCountProjection> countAllGroupByRole();

    @Query("""
            select u.accountStatus as status, count(u) as count
            from User u
            group by u.accountStatus
            """)
    List<AccountStatusCountProjection> countAllGroupByStatus();

    @Query("""
            select u.role.name as role, u.accountStatus as status, count(u) as count
            from User u
            group by u.role.name, u.accountStatus
            """)
    List<RoleStatusCountProjection> countAllGroupByRoleAndStatus();
}
