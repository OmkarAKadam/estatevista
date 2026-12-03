package com.estatevista.admin.service;

import java.security.SecureRandom;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

import com.estatevista.admin.dto.ChangeAccountRoleRequest;
import com.estatevista.admin.dto.ChangeAccountStatusRequest;
import com.estatevista.admin.dto.ChangeOwnerCapabilityRequest;
import com.estatevista.admin.dto.CreateManagedAccountRequest;
import com.estatevista.admin.dto.ManagedAccountCreatedResponse;
import com.estatevista.admin.dto.ManagedAccountResponse;
import com.estatevista.admin.dto.UpdateManagedAccountRequest;
import com.estatevista.admin.entity.OwnerAuthorization;
import com.estatevista.audit.AuditEventService;
import com.estatevista.chat.repository.ConversationRepository;
import com.estatevista.common.exception.ApiException;
import com.estatevista.common.exception.ErrorCode;
import com.estatevista.common.response.ApiErrorResponse.FieldErrorDetail;
import com.estatevista.inquiry.repository.InquiryRepository;
import com.estatevista.property.repository.PropertyRepository;
import com.estatevista.user.entity.AccountStatus;
import com.estatevista.user.entity.AgentProfile;
import com.estatevista.user.entity.Role;
import com.estatevista.user.entity.User;
import com.estatevista.user.repository.AgentProfileRepository;
import com.estatevista.user.repository.RoleRepository;
import com.estatevista.user.repository.UserRepository;
import com.estatevista.websocket.WebSocketSessionRevocationService;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/**
 * Owner-scoped management of {@code AGENT} and {@code ADMIN} accounts.
 *
 * <p>Every public operation re-reads the actor from the database and requires an
 * {@code ACTIVE}, exact-{@code ADMIN} account holding an unrevoked
 * {@code PLATFORM_OWNER} grant. The capability is never taken from the session.
 * Mutations are serialized by {@link PrivilegedAccountLock} so final-owner and
 * last-active-administrator guards remain correct under concurrency, and every
 * mutation requires the actor's current password.</p>
 *
 * <p>Buyer accounts are excluded from the list, detail, and mutation surfaces.
 * No physical deletion is performed: lifecycle changes retain the account and
 * its history. Affected sessions and sockets are revoked only after the
 * database transaction commits, so a rollback can never strand a live session
 * without its account state.</p>
 */
@Service
public class ManagedAccountService {

    private static final String OPERATION_CREATE = "ACCOUNT_CREATE";
    private static final String OPERATION_PROFILE_UPDATE = "ACCOUNT_PROFILE_UPDATE";
    private static final String OPERATION_STATUS = "ACCOUNT_STATUS_CHANGE";
    private static final String OPERATION_ROLE = "ACCOUNT_ROLE_CHANGE";
    private static final String OPERATION_OWNER = "ACCOUNT_OWNER_CHANGE";

    private static final String STATUS_ACTIVE = "ACTIVE";
    private static final String STATUS_INACTIVE = "INACTIVE";
    private static final String STATUS_SUSPENDED = "SUSPENDED";

    private static final List<String> OPEN_INQUIRY_STATUSES = List.of("NEW", "IN_PROGRESS");

    private static final int MAX_NAME_LENGTH = 100;
    private static final int MAX_PHONE_LENGTH = 20;
    private static final int MAX_AGENCY_LENGTH = 150;
    private static final int MAX_BIO_LENGTH = 2000;
    private static final int MAX_EMAIL_LENGTH = 255;

    private static final SecureRandom RANDOM = new SecureRandom();
    private static final int UNUSABLE_PASSWORD_BYTES = 32;

    private final UserRepository users;
    private final RoleRepository roles;
    private final AgentProfileRepository profiles;
    private final PropertyRepository properties;
    private final InquiryRepository inquiries;
    private final ConversationRepository conversations;
    private final OwnerAuthorizationService owners;
    private final PrivilegedAccountLock lock;
    private final PasswordEncoder passwordEncoder;
    private final AccountActionTokenService actionTokens;
    private final AuditEventService audit;
    private final org.springframework.jdbc.core.JdbcTemplate jdbc;
    private final com.estatevista.authorization.AccountAuthorizationService accounts;
    private final ObjectProvider<WebSocketSessionRevocationService> revocationProvider;

    public ManagedAccountService(
            UserRepository users,
            RoleRepository roles,
            AgentProfileRepository profiles,
            PropertyRepository properties,
            InquiryRepository inquiries,
            ConversationRepository conversations,
            OwnerAuthorizationService owners,
            PrivilegedAccountLock lock,
            PasswordEncoder passwordEncoder,
            AccountActionTokenService actionTokens,
            AuditEventService audit,
            org.springframework.jdbc.core.JdbcTemplate jdbc,
            com.estatevista.authorization.AccountAuthorizationService accounts,
            ObjectProvider<WebSocketSessionRevocationService> revocationProvider) {
        this.users = users;
        this.roles = roles;
        this.profiles = profiles;
        this.properties = properties;
        this.inquiries = inquiries;
        this.conversations = conversations;
        this.owners = owners;
        this.lock = lock;
        this.passwordEncoder = passwordEncoder;
        this.actionTokens = actionTokens;
        this.audit = audit;
        this.jdbc = jdbc;
        this.accounts = accounts;
        this.revocationProvider = revocationProvider;
    }

    @Transactional(readOnly = true)
    public org.springframework.data.domain.Page<ManagedAccountResponse> list(
            UUID actorId, int page, int size, String query, String role, AccountStatus status) {
        requireOwner(actorId, null, "ACCOUNT_READ");
        if (page < 0 || page > 10_000 || size < 1 || size > 100) {
            throw fieldError("page", "must use a page between 0 and 10000 and a size between 1 and 100");
        }
        if (query != null && query.length() > 100) {
            throw fieldError("q", "must be at most 100 characters");
        }
        String roleFilter = role == null ? null : requireManageableRole(role);
        String search = query == null ? "" : query.strip().toLowerCase(Locale.ROOT);
        return users.findManagedAccounts(roleFilter, status, search,
                        org.springframework.data.domain.PageRequest.of(page, size))
                .map(user -> toResponse(user, owners.hasActiveGrant(user.getId())));
    }

    @Transactional(readOnly = true)
    public ManagedAccountResponse get(UUID actorId, UUID userId) {
        requireOwner(actorId, null, "ACCOUNT_READ");
        User target = users.findManagedById(userId).orElseThrow(ManagedAccountService::notFound);
        return toResponse(target, owners.hasActiveGrant(target.getId()));
    }

    @Transactional
    public ManagedAccountCreatedResponse create(UUID actorId, CreateManagedAccountRequest request) {
        lock.acquire();
        User actor = requireOwner(actorId, null, OPERATION_CREATE);
        verifyCurrentPassword(actor, request.getCurrentPassword(), null, OPERATION_CREATE);

        String roleName = requireManageableRole(request.getRole());
        String firstName = requireName("firstName", request.getFirstName());
        String lastName = requireName("lastName", request.getLastName());
        String email = normalizeEmail(request.getEmail());
        if (email == null || email.length() > MAX_EMAIL_LENGTH) {
            throw fieldError("email", "must be a valid email address");
        }
        String phone = normalizePhone(request.getPhone());
        String agencyName = null;
        String bio = null;
        if (OwnerAuthorizationService.ROLE_AGENT.equals(roleName)) {
            if (!request.hasField("agencyName") || isBlank(request.getAgencyName())) {
                throw fieldError("agencyName", "is required for an agent account");
            }
            agencyName = requireAgencyName(request.getAgencyName());
            bio = normalizeBio(request.getBio());
        } else if (request.hasField("agencyName") || request.hasField("bio")) {
            throw fieldError(
                    "agencyName", "is only allowed when creating an agent account");
        }

        if (users.findByEmailIgnoreCase(email).isPresent()) {
            reject(actor.getId(), null, OPERATION_CREATE, "EMAIL_CONFLICT");
            throw emailConflict();
        }

        Role role = roles.findByName(roleName)
                .orElseThrow(() -> new IllegalStateException(
                        "Required role is missing from the roles reference table"));

        User target = new User();
        target.setRole(role);
        target.setFirstName(firstName);
        target.setLastName(lastName);
        target.setEmail(email);
        target.setPhone(phone);
        target.setPasswordHash(unusablePasswordHash());
        target.setAccountStatus(AccountStatus.INACTIVE);

        try {
            users.saveAndFlush(target);
        } catch (org.springframework.dao.DataIntegrityViolationException exception) {
            reject(actor.getId(), null, OPERATION_CREATE, "EMAIL_CONFLICT");
            throw emailConflict();
        }

        AgentProfile profile = null;
        if (OwnerAuthorizationService.ROLE_AGENT.equals(roleName)) {
            profile = new AgentProfile();
            profile.setUser(target);
            profile.setAgencyName(agencyName);
            profile.setBio(bio);
            profiles.saveAndFlush(profile);
        }

        AccountActionTokenService.IssuedToken token =
                actionTokens.issueActivation(target, actor);
        audit.recordManagedAccountCreatedInTransaction(
                target.getId(), actor.getId(), roleName, STATUS_INACTIVE, false);

        return new ManagedAccountCreatedResponse(
                toResponse(target, profile, false), token.rawToken(), token.expiresAt());
    }

    @Transactional
    public ManagedAccountResponse updateProfile(
            UUID actorId, UUID userId, UpdateManagedAccountRequest request) {
        lock.acquire();
        User actor = requireOwner(actorId, userId, OPERATION_PROFILE_UPDATE);
        verifyCurrentPassword(actor, request.getCurrentPassword(), userId, OPERATION_PROFILE_UPDATE);

        if (!request.hasAnyProfileUpdate()) {
            throw fieldError(
                    "request",
                    "must contain at least one of firstName, lastName, or phone");
        }

        User target = requireManagedForUpdate(userId);
        List<String> changedFields = new ArrayList<>();
        if (request.hasField("firstName")) {
            target.setFirstName(requireName("firstName", request.getFirstName()));
            changedFields.add("firstName");
        }
        if (request.hasField("lastName")) {
            target.setLastName(requireName("lastName", request.getLastName()));
            changedFields.add("lastName");
        }
        if (request.hasField("phone")) {
            target.setPhone(normalizePhone(request.getPhone()));
            changedFields.add("phone");
        }
        users.saveAndFlush(target);
        audit.recordManagedAccountProfileUpdatedInTransaction(
                target.getId(), actor.getId(), changedFields);
        return toResponse(target, owners.hasActiveGrant(target.getId()));
    }

    @Transactional
    public ManagedAccountResponse changeStatus(
            UUID actorId, UUID userId, ChangeAccountStatusRequest request) {
        lock.acquire();
        User actor = requireOwner(actorId, userId, OPERATION_STATUS);
        verifyCurrentPassword(actor, request.getCurrentPassword(), userId, OPERATION_STATUS);

        AccountStatus targetStatus = requireStatus(request.getStatus());
        User target = requireManagedForUpdate(userId);
        if (target.getId().equals(actor.getId())) {
            reject(actor.getId(), userId, OPERATION_STATUS, "SELF_STATUS_CHANGE");
            throw forbidden("You cannot change your own account status");
        }

        AccountStatus currentStatus = target.getAccountStatus();
        requireAllowedStatusTransition(currentStatus, targetStatus, actor.getId(), userId);

        if (targetStatus == AccountStatus.ACTIVE && actionTokens.awaitingInitialization(target)) {
            reject(actorId, userId, OPERATION_STATUS, "CREDENTIALS_NOT_INITIALIZED");
            throw conflict("The account must complete credential initialization");
        }

        if (targetStatus != AccountStatus.ACTIVE) {
            if (owners.isUsableOwner(target) && owners.countUsableOwners() <= 1) {
                reject(actor.getId(), userId, OPERATION_STATUS, "LAST_OWNER");
                throw forbidden("The last authorized owner cannot be deactivated");
            }
            if (OwnerAuthorizationService.ROLE_ADMIN.equals(roleName(target))
                    && users.countByRoleNameAndStatus(
                            OwnerAuthorizationService.ROLE_ADMIN, AccountStatus.ACTIVE) <= 1) {
                reject(actor.getId(), userId, OPERATION_STATUS, "LAST_ADMIN");
                throw forbidden("The last active administrator cannot be deactivated");
            }
        }

        target.setAccountStatus(targetStatus);
        users.saveAndFlush(target);
        audit.recordAccountStatusChangedInTransaction(
                target.getId(), actor.getId(), currentStatus.name(), targetStatus.name());
        revokeAfterCommit(target.getId());
        return toResponse(target, owners.hasActiveGrant(target.getId()));
    }

    @Transactional
    public ManagedAccountResponse changeRole(
            UUID actorId, UUID userId, ChangeAccountRoleRequest request) {
        lock.acquire();
        User actor = requireOwner(actorId, userId, OPERATION_ROLE);
        verifyCurrentPassword(actor, request.getCurrentPassword(), userId, OPERATION_ROLE);

        String targetRole = requireManageableRole(request.getRole());
        User target = requireManagedForUpdate(userId);
        String currentRole = roleName(target);
        if (currentRole.equals(targetRole)) {
            reject(actor.getId(), userId, OPERATION_ROLE, "SAME_ROLE");
            throw conflict("The account already has the requested role");
        }
        if (owners.hasActiveGrant(target.getId())) {
            reject(actor.getId(), userId, OPERATION_ROLE, "OWNER_ROLE_CHANGE");
            throw forbidden("An owner's role cannot be changed while the capability is held");
        }

        if (OwnerAuthorizationService.ROLE_AGENT.equals(currentRole)
                && OwnerAuthorizationService.ROLE_ADMIN.equals(targetRole)) {
            requireAgentCanBecomeAdmin(target, actor.getId(), userId);
        } else if (OwnerAuthorizationService.ROLE_ADMIN.equals(currentRole)
                && OwnerAuthorizationService.ROLE_AGENT.equals(targetRole)) {
            if (target.getAccountStatus() == AccountStatus.ACTIVE
                    && users.countByRoleNameAndStatus(
                            OwnerAuthorizationService.ROLE_ADMIN, AccountStatus.ACTIVE) <= 1) {
                reject(actor.getId(), userId, OPERATION_ROLE, "LAST_ADMIN");
                throw forbidden("The last active administrator cannot change roles");
            }
            ensureAgentProfile(target);
        } else {
            reject(actor.getId(), userId, OPERATION_ROLE, "INVALID_ROLE_TRANSITION");
            throw conflict("The requested role transition is not allowed");
        }

        Role role = roles.findByName(targetRole)
                .orElseThrow(() -> new IllegalStateException(
                        "Required role is missing from the roles reference table"));
        target.setRole(role);
        users.saveAndFlush(target);
        audit.recordAccountRoleChangedInTransaction(
                target.getId(), actor.getId(), currentRole, targetRole);
        revokeAfterCommit(target.getId());
        return toResponse(target, false);
    }

    @Transactional
    public ManagedAccountResponse changeOwner(
            UUID actorId, UUID userId, ChangeOwnerCapabilityRequest request) {
        lock.acquire();
        User actor = requireOwner(actorId, userId, OPERATION_OWNER);
        verifyCurrentPassword(actor, request.getCurrentPassword(), userId, OPERATION_OWNER);

        User target = requireManagedForUpdate(userId);
        if (target.getId().equals(actor.getId())) {
            reject(actor.getId(), userId, OPERATION_OWNER, "SELF_OWNER_CHANGE");
            throw forbidden("You cannot change your own owner capability");
        }

        boolean desiredOwner = Boolean.TRUE.equals(request.getOwner());
        boolean currentOwner = owners.hasActiveGrant(target.getId());
        if (desiredOwner == currentOwner) {
            reject(actor.getId(), userId, OPERATION_OWNER, "SAME_OWNER_STATE");
            throw conflict("The account already has the requested owner capability");
        }

        if (desiredOwner) {
            if (target.getAccountStatus() != AccountStatus.ACTIVE
                    || !OwnerAuthorizationService.ROLE_ADMIN.equals(roleName(target))) {
                reject(actor.getId(), userId, OPERATION_OWNER, "TARGET_NOT_ELIGIBLE");
                throw conflict("Ownership can only be granted to an active administrator");
            }
            owners.grant(actor, target);
        } else {
            OwnerAuthorization grant = owners.findGrantForUpdate(target.getId())
                    .orElseThrow(ManagedAccountService::notFound);
            if (owners.isUsableOwner(target) && owners.countUsableOwners() <= 1) {
                reject(actor.getId(), userId, OPERATION_OWNER, "LAST_OWNER");
                throw forbidden("The last authorized owner cannot lose the capability");
            }
            owners.revoke(actor, grant);
        }

        audit.recordOwnerCapabilityChangedInTransaction(
                target.getId(), actor.getId(), currentOwner, desiredOwner);
        revokeAfterCommit(target.getId());
        return toResponse(target, desiredOwner);
    }

    @Transactional
    public ManagedAccountCreatedResponse reissueActivation(UUID actorId, UUID userId, String password) {
        lock.acquire();
        String operation = "ACTIVATION_REISSUE";
        User actor = requireOwner(actorId, userId, operation);
        verifyCurrentPassword(actor, password, userId, operation);
        User target = requireManagedForUpdate(userId);
        var token = actionTokens.reissueActivation(target, actor);
        audit.recordActivationReissuedInTransaction(userId, actorId);
        return new ManagedAccountCreatedResponse(
                toResponse(target, owners.hasActiveGrant(userId)), token.rawToken(), token.expiresAt());
    }

    private User requireOwner(UUID actorId, UUID targetId, String operation) {
        User actor = owners.findUsableOwner(actorId).orElse(null);
        var authentication = org.springframework.security.core.context.SecurityContextHolder
                .getContext().getAuthentication();
        if (actor == null
                || (authentication instanceof com.estatevista.authorization.SessionAuthenticationToken session
                    && !accounts.isSessionCurrent(actorId, session))) {
            reject(actorId, targetId, operation, "OWNER_REQUIRED");
            throw forbidden("Only a platform owner may perform this operation");
        }
        return actor;
    }

    private void verifyCurrentPassword(
            User actor, String rawPassword, UUID targetId, String operation) {
        boolean matches;
        try {
            matches = rawPassword != null
                    && actor.getPasswordHash() != null
                    && passwordEncoder.matches(rawPassword, actor.getPasswordHash());
        } catch (IllegalArgumentException exception) {
            matches = false;
        }
        if (!matches) {
            reject(actor.getId(), targetId, operation, "PASSWORD_CONFIRMATION");
            throw forbidden("Current password is incorrect");
        }
    }

    private User requireManagedForUpdate(UUID userId) {
        User target = users.findByIdForUpdate(userId).orElseThrow(ManagedAccountService::notFound);
        String role = roleName(target);
        if (!OwnerAuthorizationService.ROLE_AGENT.equals(role)
                && !OwnerAuthorizationService.ROLE_ADMIN.equals(role)) {
            throw notFound();
        }
        return target;
    }

    private void requireAllowedStatusTransition(
            AccountStatus current, AccountStatus target, UUID actorId, UUID targetId) {
        boolean allowed = switch (current) {
            case ACTIVE -> target == AccountStatus.INACTIVE || target == AccountStatus.SUSPENDED;
            case INACTIVE, SUSPENDED -> target == AccountStatus.ACTIVE;
        };
        if (!allowed) {
            reject(actorId, targetId, OPERATION_STATUS, "INVALID_TRANSITION");
            throw conflict("The requested status transition is not allowed");
        }
    }

    private void requireAgentCanBecomeAdmin(User target, UUID actorId, UUID targetId) {
        if (properties.countByPrimaryAgent_Id(target.getId()) > 0
                || inquiries.countByAssignedAgent_IdAndStatusIn(
                        target.getId(), OPEN_INQUIRY_STATUSES) > 0
                || conversations.countByAssignedAgent_Id(target.getId()) > 0) {
            reject(actorId, targetId, OPERATION_ROLE, "AGENT_ASSIGNMENTS_PRESENT");
            throw conflict(
                    "The agent still holds property assignments, open inquiries, or private conversations");
        }
    }

    private void ensureAgentProfile(User target) {
        if (!profiles.existsByUserId(target.getId())) {
            AgentProfile profile = new AgentProfile();
            profile.setUser(target);
            profiles.saveAndFlush(profile);
        }
    }

    private ManagedAccountResponse toResponse(User user, boolean owner) {
        AgentProfile profile = OwnerAuthorizationService.ROLE_AGENT.equals(roleName(user))
                ? profiles.findByUserId(user.getId()).orElse(null)
                : null;
        return toResponse(user, profile, owner);
    }

    private static ManagedAccountResponse toResponse(
            User user, AgentProfile profile, boolean owner) {
        return new ManagedAccountResponse(
                user.getId(),
                roleName(user),
                user.getFirstName(),
                user.getLastName(),
                user.getEmail(),
                user.getPhone(),
                user.getAccountStatus().name(),
                owner,
                profile == null ? null : profile.getAgencyName(),
                profile == null ? null : profile.getBio(),
                user.getLastLoginAt(),
                user.getCreatedAt());
    }

    private void revokeAfterCommit(UUID userId) {
        if (userId == null) {
            return;
        }
        List<String> revoked = jdbc.queryForList(
                "delete from spring_session where principal_name = ? returning session_id",
                String.class, userId.toString());
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                try {
                    revokeNow(revoked);
                } catch (RuntimeException exception) {
                    org.slf4j.LoggerFactory.getLogger(ManagedAccountService.class)
                            .warn("Account sockets could not be closed after lifecycle commit: {}",
                                    exception.getClass().getSimpleName());
                }
            }
        });
    }

    private void revokeNow(List<String> sessionIds) {
        WebSocketSessionRevocationService revocation = revocationProvider.getIfAvailable();
        if (revocation != null) {
            for (String sessionId : sessionIds) {
                revocation.closeSocketsForSession(
                        sessionId, WebSocketSessionRevocationService.REASON_ACCOUNT_REVOKED);
            }
        }
    }

    private void reject(UUID actorId, UUID targetId, String operation, String reason) {
        audit.recordAccountOperationRejected(actorId, targetId, operation, reason);
    }

    private String unusablePasswordHash() {
        byte[] raw = new byte[UNUSABLE_PASSWORD_BYTES];
        RANDOM.nextBytes(raw);
        String randomSecret = Base64.getUrlEncoder().withoutPadding().encodeToString(raw);
        // The plaintext is generated, immediately discarded, and never logged. The
        // account cannot authenticate until the one-time activation flow sets a
        // password chosen by the account holder.
        return passwordEncoder.encode(randomSecret);
    }

    private static String requireManageableRole(String value) {
        String role = normalizeToken(value);
        if (!OwnerAuthorizationService.ROLE_AGENT.equals(role)
                && !OwnerAuthorizationService.ROLE_ADMIN.equals(role)) {
            throw fieldError("role", "must be AGENT or ADMIN");
        }
        return role;
    }

    private static AccountStatus requireStatus(String value) {
        String status = normalizeToken(value);
        if (STATUS_ACTIVE.equals(status)) {
            return AccountStatus.ACTIVE;
        }
        if (STATUS_INACTIVE.equals(status)) {
            return AccountStatus.INACTIVE;
        }
        if (STATUS_SUSPENDED.equals(status)) {
            return AccountStatus.SUSPENDED;
        }
        throw fieldError("status", "must be ACTIVE, INACTIVE, or SUSPENDED");
    }

    private static String requireName(String field, String value) {
        if (isBlank(value)) {
            throw fieldError(field, "must not be blank");
        }
        String trimmed = value.trim();
        if (trimmed.length() > MAX_NAME_LENGTH) {
            throw fieldError(field, "must be at most " + MAX_NAME_LENGTH + " characters");
        }
        return trimmed;
    }

    private static String requireAgencyName(String value) {
        String trimmed = value.trim();
        if (trimmed.length() > MAX_AGENCY_LENGTH) {
            throw fieldError(
                    "agencyName", "must be at most " + MAX_AGENCY_LENGTH + " characters");
        }
        return trimmed;
    }

    private static String normalizeBio(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        if (trimmed.isEmpty()) {
            return null;
        }
        if (trimmed.length() > MAX_BIO_LENGTH) {
            throw fieldError("bio", "must be at most " + MAX_BIO_LENGTH + " characters");
        }
        return trimmed;
    }

    private static String normalizePhone(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        if (trimmed.isEmpty()) {
            return null;
        }
        if (trimmed.length() > MAX_PHONE_LENGTH) {
            throw fieldError("phone", "must be at most " + MAX_PHONE_LENGTH + " characters");
        }
        return trimmed;
    }

    private static String normalizeEmail(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed.toLowerCase(Locale.ROOT);
    }

    private static String normalizeToken(String value) {
        return value == null ? "" : value.trim().toUpperCase(Locale.ROOT);
    }

    private static boolean isBlank(String value) {
        return value == null || value.trim().isEmpty();
    }

    private static String roleName(User user) {
        return user.getRole() == null ? null : user.getRole().getName();
    }

    private static ApiException fieldError(String field, String message) {
        return new ApiException(
                ErrorCode.VALIDATION_ERROR,
                ErrorCode.VALIDATION_ERROR.defaultMessage(),
                List.of(new FieldErrorDetail(field, message)));
    }

    private static ApiException forbidden(String message) {
        return new ApiException(ErrorCode.FORBIDDEN, message);
    }

    private static ApiException conflict(String message) {
        return new ApiException(ErrorCode.CONFLICT, message);
    }

    private static ApiException notFound() {
        return new ApiException(ErrorCode.NOT_FOUND, "Account not found");
    }

    private static ApiException emailConflict() {
        return new ApiException(
                ErrorCode.CONFLICT,
                "An account with that email address already exists");
    }
}
