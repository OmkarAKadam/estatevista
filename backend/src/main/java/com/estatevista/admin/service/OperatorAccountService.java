package com.estatevista.admin.service;

import java.security.SecureRandom;
import java.time.Instant;
import java.util.Base64;
import java.util.Locale;
import java.util.UUID;

import com.estatevista.admin.entity.OwnerAuthorization;
import com.estatevista.admin.repository.OwnerAuthorizationRepository;
import com.estatevista.audit.AuditEventService;
import com.estatevista.user.entity.AccountStatus;
import com.estatevista.user.entity.Role;
import com.estatevista.user.entity.User;
import com.estatevista.user.repository.RoleRepository;
import com.estatevista.user.repository.UserRepository;

import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Operator-only bootstrap and break-glass recovery of the {@code PLATFORM_OWNER}
 * capability (S8-D17).
 *
 * <p>This service is reachable only from the non-web operator runner. It is not
 * exposed by any controller, is never called during ordinary startup, and is
 * serialized by the same privileged-account advisory lock as owner mutations.</p>
 *
 * <p>Bootstrap refuses when any owner grant row exists, including a revoked
 * grant. That makes the command one-shot: it cannot be re-run to create another
 * initial owner. Recovery refuses while any usable owner exists and may only
 * grant the capability to an existing {@code ACTIVE ADMIN}; it never creates an
 * account, resets a password, or issues an authentication bypass.</p>
 */
@Service
public class OperatorAccountService {

    public static final String MODE_BOOTSTRAP = "BOOTSTRAP";
    public static final String MODE_RECOVERY = "RECOVERY";

    private static final String STATUS_INACTIVE = "INACTIVE";
    private static final int MAX_NAME_LENGTH = 100;
    private static final int MAX_EMAIL_LENGTH = 255;
    private static final int UNUSABLE_PASSWORD_BYTES = 32;
    private static final SecureRandom RANDOM = new SecureRandom();

    private final UserRepository users;
    private final RoleRepository roles;
    private final OwnerAuthorizationRepository authorizations;
    private final OwnerAuthorizationService owners;
    private final AccountActionTokenService actionTokens;
    private final PrivilegedAccountLock lock;
    private final PasswordEncoder passwordEncoder;
    private final AuditEventService audit;
    private final org.springframework.jdbc.core.JdbcTemplate jdbc;
    private final com.estatevista.email.TransactionalEmailService delivery;

    public OperatorAccountService(
            UserRepository users,
            RoleRepository roles,
            OwnerAuthorizationRepository authorizations,
            OwnerAuthorizationService owners,
            AccountActionTokenService actionTokens,
            PrivilegedAccountLock lock,
            PasswordEncoder passwordEncoder,
            AuditEventService audit, org.springframework.jdbc.core.JdbcTemplate jdbc,
            com.estatevista.email.TransactionalEmailService delivery) {
        this.users = users;
        this.roles = roles;
        this.authorizations = authorizations;
        this.owners = owners;
        this.actionTokens = actionTokens;
        this.lock = lock;
        this.passwordEncoder = passwordEncoder;
        this.audit = audit;
        this.jdbc = jdbc;
        this.delivery = delivery;
    }

    /** Creates one INACTIVE ADMIN, its owner grant, and its activation token. */
    @Transactional
    public OperatorResult bootstrap(
            String email, String firstName, String lastName) {
        delivery.requireInvitationChannel();
        lock.acquire();
        String normalizedEmail = requireEmail(email);
        String first = requireName("first name", firstName);
        String last = requireName("last name", lastName);

        if (authorizations.count() > 0) {
            throw new IllegalStateException(
                    "Bootstrap refused: an owner grant already exists. Use recovery mode instead.");
        }
        if (users.findByEmailIgnoreCase(normalizedEmail).isPresent()) {
            throw new IllegalStateException(
                    "Bootstrap refused: an account with that email already exists.");
        }

        Role adminRole = roles.findByName(OwnerAuthorizationService.ROLE_ADMIN)
                .orElseThrow(() -> new IllegalStateException(
                        "Required role is missing from the roles reference table"));

        User admin = new User();
        admin.setRole(adminRole);
        admin.setFirstName(first);
        admin.setLastName(last);
        admin.setEmail(normalizedEmail);
        admin.setPasswordHash(unusablePasswordHash());
        admin.setAccountStatus(AccountStatus.INACTIVE);
        users.saveAndFlush(admin);

        OwnerAuthorization grant = owners.grantByOperator(admin);
        AccountActionTokenService.IssuedToken token =
                actionTokens.issueActivation(admin, null);

        audit.recordManagedAccountCreatedInTransaction(
                admin.getId(), null, OwnerAuthorizationService.ROLE_ADMIN,
                STATUS_INACTIVE, true);
        audit.recordOperatorOwnerGrantInTransaction(admin.getId(), MODE_BOOTSTRAP);

        return new OperatorResult(
                MODE_BOOTSTRAP,
                admin.getId(),
                admin.getEmail(),
                delivery.deliverInvitation(admin, token),
                token.expiresAt(),
                grant.getGrantedAt());
    }

    /** Grants the capability to an existing ACTIVE ADMIN after an owner lockout. */
    @Transactional
    public OperatorResult recover(String email) {
        lock.acquire();
        String normalizedEmail = requireEmail(email);

        if (authorizations.count() == 0) {
            throw new IllegalStateException("Recovery refused: use bootstrap to initialize ownership.");
        }
        if (owners.countUsableOwners() > 0) {
            throw new IllegalStateException(
                    "Recovery refused: a usable platform owner already exists.");
        }

        boolean pendingOwner = owners.activeOwnerUserIds().stream()
                .map(users::findById)
                .flatMap(java.util.Optional::stream)
                .anyMatch(user -> owners.hasPendingOwnerActivation(user) && actionTokens.awaitingInitialization(user));
        if (pendingOwner) {
            throw new IllegalStateException("A pending owner exists. Use reissue to recover its activation.");
        }

        User target = users.findByEmailForLogin(normalizedEmail)
                .orElseThrow(() -> new IllegalStateException(
                        "Recovery refused: no account exists with that email."));
        if (target.getRole() == null
                || !OwnerAuthorizationService.ROLE_ADMIN.equals(target.getRole().getName())
                || target.getAccountStatus() != AccountStatus.ACTIVE) {
            throw new IllegalStateException(
                    "Recovery refused: the target must be an existing ACTIVE ADMIN.");
        }

        OwnerAuthorization grant = owners.grantByOperator(target);
        audit.recordOperatorOwnerGrantInTransaction(target.getId(), MODE_RECOVERY);
        jdbc.update("delete from spring_session where principal_name = ?", target.getId().toString());

        return new OperatorResult(
                MODE_RECOVERY,
                target.getId(),
                target.getEmail(),
                null,
                null,
                grant.getGrantedAt());
    }

    @Transactional
    public OperatorResult reissue(String email) {
        delivery.requireInvitationChannel();
        lock.acquire();
        if (owners.countUsableOwners() > 0) {
            throw new IllegalStateException("An active owner must perform activation reissuance.");
        }
        User target = users.findByEmailIgnoreCase(requireEmail(email))
                .filter(owners::hasPendingOwnerActivation)
                .orElseThrow(() -> new IllegalStateException("No eligible pending owner was found."));
        var token = actionTokens.reissueActivation(target, null);
        audit.recordActivationReissuedInTransaction(target.getId(), null);
        return new OperatorResult("REISSUE", target.getId(), target.getEmail(),
                delivery.deliverInvitation(target, token), token.expiresAt(), null);
    }

    private String unusablePasswordHash() {
        byte[] raw = new byte[UNUSABLE_PASSWORD_BYTES];
        RANDOM.nextBytes(raw);
        String discardedSecret = Base64.getUrlEncoder().withoutPadding().encodeToString(raw);
        // The plaintext is generated, immediately discarded, and never logged. The
        // account cannot authenticate until activation sets an operator-chosen
        // password through the public activation endpoint.
        return passwordEncoder.encode(discardedSecret);
    }

    private static String requireEmail(String value) {
        if (value == null || value.isBlank()) {
            throw new IllegalStateException("Operator email is required.");
        }
        String email = value.trim().toLowerCase(Locale.ROOT);
        if (email.length() > MAX_EMAIL_LENGTH
                || !email.matches("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$")) {
            throw new IllegalStateException("Operator email is not a valid email address.");
        }
        return email;
    }

    private static String requireName(String label, String value) {
        if (value == null || value.isBlank()) {
            throw new IllegalStateException("Operator " + label + " is required.");
        }
        String trimmed = value.trim();
        if (trimmed.length() > MAX_NAME_LENGTH) {
            throw new IllegalStateException(
                    "Operator " + label + " must be at most " + MAX_NAME_LENGTH + " characters.");
        }
        return trimmed;
    }

    /** Safe operator result. The raw token is non-null only for bootstrap. */
    public record OperatorResult(
            String mode,
            UUID accountId,
            String email,
            String rawActivationToken,
            Instant activationExpiresAt,
            Instant grantedAt) {
        @Override
        public String toString() {
            return "OperatorResult[mode=" + mode + ", accountId=" + accountId + "]";
        }
    }
}
