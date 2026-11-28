package com.estatevista.user.repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import com.estatevista.dashboard.repository.AccountStatusCountProjection;
import com.estatevista.dashboard.repository.RoleCountProjection;
import com.estatevista.dashboard.repository.RoleStatusCountProjection;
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

    /**
     * Case-insensitive account lookup by email. The database enforces
     * case-insensitive uniqueness (§5.2, §23.1 E); this lookup matches that
     * contract for authentication and account checks.
     */
    Optional<User> findByEmailIgnoreCase(String email);

    /** Serializes account-status-sensitive checks for transactional workflows. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select u from User u join fetch u.role where u.id = :id")
    Optional<User> findByIdForUpdate(@Param("id") UUID id);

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
