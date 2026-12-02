package com.estatevista.admin.service;

import java.time.Instant;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import com.estatevista.admin.entity.OwnerAuthorization;
import com.estatevista.admin.repository.OwnerAuthorizationRepository;
import com.estatevista.common.exception.ApiException;
import com.estatevista.common.exception.ErrorCode;
import com.estatevista.user.entity.AccountStatus;
import com.estatevista.user.entity.User;
import com.estatevista.user.repository.UserRepository;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Database-backed {@code PLATFORM_OWNER} capability checks and grant/revoke.
 *
 * <p>The capability is never a Spring role authority and is never trusted from
 * the session. Every call reads the grant and the account role/status from the
 * database. An owner must be an {@code ACTIVE}, exact-{@code ADMIN} account.</p>
 */
@Service
public class OwnerAuthorizationService {

    public static final String ROLE_ADMIN = "ADMIN";
    public static final String ROLE_AGENT = "AGENT";

    private final OwnerAuthorizationRepository authorizations;
    private final UserRepository userRepository;

    public OwnerAuthorizationService(
            OwnerAuthorizationRepository authorizations,
            UserRepository userRepository) {
        this.authorizations = authorizations;
        this.userRepository = userRepository;
    }

    /** Returns the active grant for a user, if one exists. */
    @Transactional(readOnly = true)
    public Optional<OwnerAuthorization> findActiveGrant(UUID userId) {
        return authorizations.findByUserId(userId)
                .filter(OwnerAuthorization::isActive);
    }

    /** Resolves an owner only when the account is currently usable. */
    @Transactional(readOnly = true)
    public Optional<User> findUsableOwner(UUID userId) {
        if (userId == null) {
            return Optional.empty();
        }
        return userRepository.findById(userId)
                .filter(this::isUsableOwner);
    }

    /**
     * Re-reads the database and requires an {@code ACTIVE}, exact-{@code ADMIN}
     * account with an unrevoked {@code PLATFORM_OWNER} grant.
     */
    @Transactional(readOnly = true)
    public User requireUsableOwner(UUID userId) {
        return findUsableOwner(userId).orElseThrow(OwnerAuthorizationService::forbidden);
    }

    public boolean isUsableOwner(User user) {
        if (user == null
                || user.getId() == null
                || user.getAccountStatus() != AccountStatus.ACTIVE
                || user.getRole() == null
                || !ROLE_ADMIN.equals(user.getRole().getName())) {
            return false;
        }
        return authorizations.existsByUserIdAndRevokedAtIsNull(user.getId());
    }

    boolean hasPendingOwnerActivation(User user) {
        return user.getAccountStatus() == AccountStatus.INACTIVE
                && ROLE_ADMIN.equals(user.getRole().getName())
                && hasActiveGrant(user.getId());
    }

    public boolean hasActiveGrant(UUID userId) {
        return userId != null && authorizations.existsByUserIdAndRevokedAtIsNull(userId);
    }

    /** Counts owners that can currently exercise the capability. */
    @Transactional(readOnly = true)
    public long countUsableOwners() {
        return authorizations.countUsableOwners(AccountStatus.ACTIVE, ROLE_ADMIN);
    }

    /** Active grant owner IDs for list presentation only; never an authority. */
    @Transactional(readOnly = true)
    public Set<UUID> activeOwnerUserIds() {
        return Set.copyOf(authorizations.findActiveOwnerUserIds());
    }

    /** Locks the grant row for a revoke decision inside the caller's transaction. */
    @Transactional
    public Optional<OwnerAuthorization> findGrantForUpdate(UUID userId) {
        return authorizations.findByUserIdForUpdate(userId);
    }

    /**
     * Grants the capability. A previously revoked row is reactivated rather than
     * deleted or duplicated. The caller owns transaction and locking boundaries.
     */
    @Transactional
    public OwnerAuthorization grant(User actor, User target) {
        OwnerAuthorization authorization = authorizations.findByUserIdForUpdate(target.getId())
                .orElseGet(OwnerAuthorization::new);
        Instant now = Instant.now();
        if (authorization.getId() == null) {
            authorization.setUser(target);
            authorization.setGrantedAt(now);
        } else {
            authorization.setGrantedAt(now);
        }
        authorization.setGrantedBy(actor);
        authorization.setRevokedAt(null);
        authorization.setRevokedBy(null);
        return authorizations.saveAndFlush(authorization);
    }

    /**
     * Operator-only grant used by the non-web bootstrap/recovery runner. No
     * actor exists for a console operation, so {@code granted_by} stays null and
     * the operator audit event carries the mode. A revoked row is reactivated
     * rather than duplicated.
     */
    @Transactional
    public OwnerAuthorization grantByOperator(User target) {
        OwnerAuthorization authorization = authorizations.findByUserIdForUpdate(target.getId())
                .orElseGet(OwnerAuthorization::new);
        authorization.setGrantedAt(Instant.now());
        if (authorization.getId() == null) {
            authorization.setUser(target);
        }
        authorization.setGrantedBy(null);
        authorization.setRevokedAt(null);
        authorization.setRevokedBy(null);
        return authorizations.saveAndFlush(authorization);
    }

    /**
     * Revokes the capability while retaining the row as history. The caller must
     * have already enforced the final-owner guard.
     */
    @Transactional
    public OwnerAuthorization revoke(User actor, OwnerAuthorization authorization) {
        authorization.setRevokedAt(Instant.now());
        authorization.setRevokedBy(actor);
        return authorizations.saveAndFlush(authorization);
    }

    private static ApiException forbidden() {
        return new ApiException(
                ErrorCode.FORBIDDEN,
                "Only a platform owner may perform this operation");
    }
}
