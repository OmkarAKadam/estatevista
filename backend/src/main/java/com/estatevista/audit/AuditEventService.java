package com.estatevista.audit;

import java.net.InetAddress;
import java.net.UnknownHostException;
import java.time.Instant;
import java.util.Collection;
import java.util.UUID;

import com.estatevista.audit.entity.AuditLog;
import com.estatevista.audit.repository.AuditLogRepository;
import com.estatevista.common.logging.CorrelationIdFilter;
import com.estatevista.user.entity.User;
import com.estatevista.user.repository.UserRepository;

import jakarta.servlet.http.HttpServletRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

/**
 * Writes append-only, redacted audit rows for security-relevant events (D-11).
 *
 * <p>Only outcomes, safe identifiers, correlation IDs, and client addresses are
 * recorded. Passwords, password hashes, CSRF tokens, session identifiers,
 * cookies, authorization headers, bearer credentials, and private content are
 * never accepted by this API and therefore cannot be persisted.</p>
 *
 * <p>Most writes use a new transaction so a failed login, a rolled-back
 * rate-limit check, or a caller's read-only transaction cannot suppress the
 * audit record; those failures are logged with the action and correlation ID
 * but do not change the primary request outcome. The image-deletion audit is
 * the deliberate exception: it participates in the caller's transaction so the
 * audit row, metadata removal, and durable cleanup task commit or roll back
 * together.</p>
 */
@Service
public class AuditEventService {

    public static final String ACTION_REGISTER = "AUTH_REGISTER";
    public static final String ACTION_LOGIN_SUCCESS = "AUTH_LOGIN_SUCCESS";
    public static final String ACTION_LOGIN_FAILURE = "AUTH_LOGIN_FAILURE";
    public static final String ACTION_LOGOUT = "AUTH_LOGOUT";
    public static final String ACTION_RATE_LIMIT_REJECTED = "SECURITY_RATE_LIMIT_TRIGGERED";
    public static final String ACTION_CSRF_FAILURE = "SECURITY_CSRF_FAILURE";
    public static final String ACTION_ACCESS_DENIED = "SECURITY_ACCESS_DENIED";
    public static final String ACTION_WS_AUTH_FAILURE = "SECURITY_WS_AUTH_FAILURE";
    public static final String ACTION_WS_SESSION_REVOKED = "SECURITY_WS_SESSION_REVOKED";
    public static final String ACTION_PROPERTY_CREATE = "PROPERTY_CREATE";
    public static final String ACTION_PROPERTY_UPDATE = "PROPERTY_UPDATE";
    public static final String ACTION_PROPERTY_STATUS_CHANGED = "PROPERTY_STATUS_CHANGED";
    public static final String ACTION_PROPERTY_ARCHIVE = "PROPERTY_ARCHIVE";
    public static final String ACTION_PROPERTY_ASSIGNMENT = "PROPERTY_ASSIGNMENT";
    public static final String ACTION_IMAGE_UPLOAD = "PROPERTY_IMAGE_UPLOAD";
    public static final String ACTION_IMAGE_METADATA = "PROPERTY_IMAGE_METADATA";
    public static final String ACTION_IMAGE_PRIMARY = "PROPERTY_IMAGE_PRIMARY";
    public static final String ACTION_IMAGE_DELETE = "PROPERTY_IMAGE_DELETE";
    public static final String ACTION_IMAGE_CLEANUP = "PROPERTY_IMAGE_CLEANUP";
    public static final String ACTION_IMAGE_FAILURE = "PROPERTY_IMAGE_FAILURE";
    public static final String ACTION_INQUIRY_STATUS_CHANGED = "INQUIRY_STATUS_CHANGED";
    public static final String ACTION_CONVERSATION_CREATE = "CONVERSATION_CREATE";
    public static final String ACTION_MESSAGE_CREATE = "MESSAGE_CREATE";
    public static final String ACTION_MESSAGE_REJECTED = "MESSAGE_REJECTED";
    public static final String ACTION_READ_STATE_UPDATE = "READ_STATE_UPDATE";
    public static final String ACTION_ACCOUNT_CREATE = "ACCOUNT_CREATE";
    public static final String ACTION_ACCOUNT_PROFILE_UPDATE = "ACCOUNT_PROFILE_UPDATE";
    public static final String ACTION_ACCOUNT_STATUS_CHANGED = "ACCOUNT_STATUS_CHANGED";
    public static final String ACTION_ACCOUNT_ROLE_CHANGED = "ACCOUNT_ROLE_CHANGED";
    public static final String ACTION_ACCOUNT_OWNER_CHANGED = "ACCOUNT_OWNER_CHANGED";
    public static final String ACTION_ACCOUNT_ACTIVATION = "ACCOUNT_ACTIVATION";
    public static final String ACTION_OPERATOR_OWNER_GRANT = "OPERATOR_OWNER_GRANT";
    public static final String ACTION_ACCOUNT_OPERATION_REJECTED = "ACCOUNT_OPERATION_REJECTED";

    private static final Logger log = LoggerFactory.getLogger(AuditEventService.class);
    private static final String AUDITED_ATTRIBUTE_PREFIX =
            AuditEventService.class.getName() + ".audited.";

    private final AuditLogRepository auditLogRepository;
    private final UserRepository userRepository;
    private final TransactionTemplate transactionTemplate;

    @Autowired
    public AuditEventService(
            AuditLogRepository auditLogRepository,
            UserRepository userRepository,
            PlatformTransactionManager transactionManager) {
        this.auditLogRepository = auditLogRepository;
        this.userRepository = userRepository;
        this.transactionTemplate = new TransactionTemplate(transactionManager);
        this.transactionTemplate.setPropagationBehavior(
                TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    }

    public void recordRegistration(UUID userId) {
        write(ACTION_REGISTER, "USER", userId, userId, "{\"outcome\":\"REGISTERED\"}", null);
    }

    public void recordLoginSuccess(UUID userId) {
        write(ACTION_LOGIN_SUCCESS, "USER", userId, userId, "{\"outcome\":\"SUCCESS\"}", null);
    }

    public enum GoogleOAuthOutcome {
        SIGNED_IN, REGISTERED, LINK_STARTED, LINKED, SIGN_IN_REJECTED, LINK_START_REJECTED,
        LINK_REJECTED, CALLBACK_RATE_LIMITED
    }

    public void recordGoogleOAuth(GoogleOAuthOutcome outcome, UUID userId, HttpServletRequest request) {
        write("AUTH_GOOGLE_" + outcome.name(), "AUTHENTICATION", userId, userId, null, request);
    }

    public void recordGoogleOAuthSuccessInTransaction(GoogleOAuthOutcome outcome, UUID userId) {
        writeInCurrentTransaction("AUTH_GOOGLE_" + outcome.name(), "AUTHENTICATION", userId, userId, null);
    }

    public void recordSessionIssuanceInTransaction(UUID userId, int evictions) {
        writeInCurrentTransaction(ACTION_LOGIN_SUCCESS, "USER", userId, userId, "{\"outcome\":\"SUCCESS\"}");
        if (evictions > 0) {
            recordSessionEvictionsInTransaction(userId, evictions);
        }
    }

    public void recordSessionEvictionsInTransaction(UUID userId, int evictions) {
        if (evictions <= 0) return;
        writeInCurrentTransaction("SESSION_LIMIT_EVICTION", "USER", userId, userId,
                "{\"evictedCount\":" + evictions + "}");
    }

    public void recordLoginFailure() {
        write(ACTION_LOGIN_FAILURE, "AUTHENTICATION", null, null,
                "{\"outcome\":\"INVALID_CREDENTIALS\"}", null);
    }

    public void recordLogout(UUID userId) {
        write(ACTION_LOGOUT, "USER", userId, userId, "{\"outcome\":\"LOGOUT\"}", null);
    }

    /** Records a successful property creation using only server-owned identifiers. */
    public void recordPropertyCreated(UUID propertyId, UUID actorId) {
        write(ACTION_PROPERTY_CREATE, "PROPERTY", propertyId, actorId,
                "{\"outcome\":\"SUCCESS\",\"status\":\"DRAFT\"}", null);
    }

    /** Records a successful managed property update. */
    public void recordPropertyUpdated(UUID propertyId, UUID actorId) {
        write(ACTION_PROPERTY_UPDATE, "PROPERTY", propertyId, actorId,
                "{\"outcome\":\"SUCCESS\"}", null);
    }

    /**
     * Records an accepted or rejected property lifecycle attempt. Only server-side
     * status names, a coarse result code, and safe identifiers are persisted.
     */
    public void recordPropertyStatusChange(
            UUID propertyId, UUID actorId, String fromStatus, String toStatus,
            String result, boolean accepted) {
        String outcome = accepted ? "SUCCESS" : "REJECTED";
        String before = "{\"outcome\":" + jsonToken(outcome)
                + ",\"fromStatus\":" + jsonToken(fromStatus) + "}";
        String after = "{\"outcome\":" + jsonToken(outcome)
                + ",\"toStatus\":" + jsonToken(toStatus)
                + ",\"result\":" + jsonToken(result) + "}";
        write(ACTION_PROPERTY_STATUS_CHANGED, "PROPERTY", propertyId, actorId,
                before, after, null);
    }

    public void recordPropertyStatusChangeInTransaction(
            UUID propertyId, UUID actorId, String fromStatus, String toStatus) {
        writeInCurrentTransaction(ACTION_PROPERTY_STATUS_CHANGED, "PROPERTY", propertyId, actorId,
                "{\"outcome\":\"SUCCESS\",\"fromStatus\":" + jsonToken(fromStatus) + "}",
                "{\"outcome\":\"SUCCESS\",\"toStatus\":" + jsonToken(toStatus) + ",\"result\":\"ACCEPTED\"}");
    }

    public void recordModerationInTransaction(UUID actor, UUID report, UUID property, String action,
            String previous, String current, String outcome, String reason) {
        var json = tools.jackson.databind.json.JsonMapper.shared();
        var before = json.createObjectNode().put("fromStatus", previous);
        var after = json.createObjectNode().put("propertyId", property.toString()).put("toStatus", current);
        if (outcome != null) after.put("outcome", outcome);
        if (reason != null) after.put("reason", reason);
        writeInCurrentTransaction("REPORT_" + action, "PROPERTY_REPORT", report, actor,
                before.toString(), after.toString());
    }

    /** Records a successful logical archive (never a physical deletion). */
    public void recordPropertyArchived(UUID propertyId, UUID actorId) {
        write(ACTION_PROPERTY_ARCHIVE, "PROPERTY", propertyId, actorId,
                "{\"outcome\":\"SUCCESS\",\"status\":\"ARCHIVED\"}", null);
    }

    /**
     * Records a successful administrator reassignment using only server-owned
     * identifiers. No private or credential data is included in the snapshots.
     */
    public void recordPropertyAssignment(
            UUID propertyId, UUID actorId, UUID previousAgentId, UUID newAgentId) {
        String before = "{\"outcome\":\"SUCCESS\",\"primaryAgentId\":"
                + jsonUuid(previousAgentId) + "}";
        String after = "{\"outcome\":\"SUCCESS\",\"primaryAgentId\":"
                + jsonUuid(newAgentId) + "}";
        write(ACTION_PROPERTY_ASSIGNMENT, "PROPERTY", propertyId, actorId,
                before, after, null);
    }

    /** Records a successful backend-mediated image upload. */
    public void recordImageUpload(
            UUID propertyId, UUID imageId, UUID actorId, String storageProvider) {
        write(ACTION_IMAGE_UPLOAD, "PROPERTY_IMAGE", imageId, actorId,
                "{\"outcome\":\"SUCCESS\",\"propertyId\":" + jsonUuid(propertyId)
                        + ",\"storageProvider\":" + jsonToken(storageProvider) + "}",
                null);
    }

    /** Records a metadata-only image update; no bytes or provider ID is logged. */
    public void recordImageMetadata(UUID propertyId, UUID imageId, UUID actorId) {
        write(ACTION_IMAGE_METADATA, "PROPERTY_IMAGE", imageId, actorId,
                "{\"outcome\":\"SUCCESS\",\"propertyId\":" + jsonUuid(propertyId) + "}",
                null);
    }

    /** Records an explicit primary-image change, including the previous image ID. */
    public void recordImagePrimary(
            UUID propertyId, UUID imageId, UUID previousImageId, UUID actorId) {
        write(ACTION_IMAGE_PRIMARY, "PROPERTY_IMAGE", imageId, actorId,
                "{\"outcome\":\"SUCCESS\",\"propertyId\":" + jsonUuid(propertyId)
                        + ",\"previousImageId\":" + jsonUuid(previousImageId) + "}",
                null);
    }

    /** Records an explicit image deletion with no automatic replacement. */
    public void recordImageDelete(UUID propertyId, UUID imageId, UUID actorId) {
        write(ACTION_IMAGE_DELETE, "PROPERTY_IMAGE", imageId, actorId,
                "{\"outcome\":\"SUCCESS\",\"propertyId\":" + jsonUuid(propertyId)
                        + ",\"replacement\":\"NONE\"}",
                null);
    }

    /**
     * Records image deletion inside the caller's transaction. The deletion ADR
     * requires the audit row, metadata removal, and outbox insert to commit or
     * roll back together, so this method deliberately does not use the
     * independent {@link #transactionTemplate} audit sink.
     */
    public void recordImageDeleteInTransaction(UUID propertyId, UUID imageId, UUID actorId) {
        writeInCurrentTransaction(ACTION_IMAGE_DELETE, "PROPERTY_IMAGE", imageId, actorId,
                "{\"outcome\":\"SUCCESS\",\"propertyId\":" + jsonUuid(propertyId)
                        + ",\"replacement\":\"NONE\"}");
    }

    /**
     * Records one real inquiry status transition inside the caller's transaction.
     * Only server-owned identifiers, status names, the server event time, and the
     * correlation ID are persisted; inquiry subject and message are never passed
     * to the audit subsystem.
     */
    public void recordInquiryStatusChangeInTransaction(
            UUID inquiryId,
            UUID actorId,
            UUID propertyId,
            UUID buyerId,
            UUID assignedAgentId,
            String fromStatus,
            String toStatus,
            Instant occurredAt) {
        String before = "{\"outcome\":\"SUCCESS\",\"fromStatus\":"
                + jsonToken(fromStatus) + "}";
        String after = "{\"outcome\":\"SUCCESS\",\"toStatus\":" + jsonToken(toStatus)
                + ",\"propertyId\":" + jsonUuid(propertyId)
                + ",\"buyerId\":" + jsonUuid(buyerId)
                + ",\"assignedAgentId\":" + jsonUuid(assignedAgentId)
                + ",\"occurredAt\":\"" + occurredAt + "\"}";
        // saveAndFlush makes an audit failure roll back the inquiry mutation.
        auditLogRepository.saveAndFlush(buildEntry(
                ACTION_INQUIRY_STATUS_CHANGED, "INQUIRY", inquiryId, actorId,
                before, after, null));
    }

    /**
     * Records a conversation creation in the caller's transaction. Only server
     * identifiers are accepted; no message content is ever passed to audit.
     */
    public void recordConversationCreatedInTransaction(
            UUID conversationId, UUID actorId, UUID propertyId, UUID assignedAgentId) {
        writeInCurrentTransaction(ACTION_CONVERSATION_CREATE, "CONVERSATION", conversationId, actorId,
                "{\"outcome\":\"SUCCESS\",\"propertyId\":" + jsonUuid(propertyId)
                        + ",\"assignedAgentId\":" + jsonUuid(assignedAgentId) + "}");
    }

    /**
     * Records one persisted message in the caller's transaction so a rollback
     * cannot leave an audit row without a message. Content is deliberately not
     * an argument and therefore cannot be persisted here.
     */
    public void recordMessageCreatedInTransaction(
            UUID messageId, UUID actorId, UUID conversationId, UUID idempotencyKey,
            Instant occurredAt) {
        writeInCurrentTransaction(ACTION_MESSAGE_CREATE, "MESSAGE", messageId, actorId,
                "{\"outcome\":\"SUCCESS\",\"conversationId\":" + jsonUuid(conversationId)
                        + ",\"idempotencyKey\":" + jsonUuid(idempotencyKey)
                        + ",\"occurredAt\":\"" + occurredAt + "\"}");
    }

    /**
     * Records a rejected chat send in the independent audit sink. A rejection has
     * no durable message row, so this write must survive the failed persistence
     * transaction. Only safe identifiers, a coarse reason, and a correlation ID
     * are accepted; message content is deliberately not an argument.
     */
    public void recordMessageRejected(
            UUID actorId,
            UUID conversationId,
            UUID messageId,
            UUID idempotencyKey,
            String reason,
            UUID correlationId) {
        String payload = "{\"outcome\":\"REJECTED\",\"conversationId\":"
                + jsonUuid(conversationId)
                + ",\"messageId\":" + jsonUuid(messageId)
                + ",\"idempotencyKey\":" + jsonUuid(idempotencyKey)
                + ",\"reason\":" + jsonToken(reason)
                + ",\"correlationId\":\""
                + (correlationId == null ? UUID.randomUUID() : correlationId) + "\"}";
        write(ACTION_MESSAGE_REJECTED, "MESSAGE", messageId, actorId, payload, null);
    }

    /** Records a monotonic read-state advance without exposing message content. */
    public void recordReadStateUpdatedInTransaction(
            UUID conversationId, UUID actorId, UUID lastReadMessageId, Instant occurredAt) {
        writeInCurrentTransaction(ACTION_READ_STATE_UPDATE, "CONVERSATION_READ_STATE", conversationId, actorId,
                "{\"outcome\":\"SUCCESS\",\"lastReadMessageId\":" + jsonUuid(lastReadMessageId)
                        + ",\"occurredAt\":\"" + occurredAt + "\"}");
    }

    /** Records the eventual provider-cleanup outcome for a committed deletion. */
    public void recordImageCleanup(
            UUID propertyId, UUID imageId, UUID actorId, String outcome) {
        write(ACTION_IMAGE_CLEANUP, "PROPERTY_IMAGE", imageId, actorId,
                "{\"outcome\":" + jsonToken(outcome)
                        + ",\"propertyId\":" + jsonUuid(propertyId) + "}",
                null);
    }

    /** Records a safe image-operation failure reason without provider details. */
    public void recordImageFailure(
            UUID propertyId, UUID imageId, UUID actorId, String action, String reason) {
        write(ACTION_IMAGE_FAILURE, "PROPERTY_IMAGE", imageId, actorId,
                "{\"outcome\":\"FAILURE\",\"action\":" + jsonToken(action)
                        + ",\"propertyId\":" + jsonUuid(propertyId)
                        + ",\"reason\":" + jsonToken(reason) + "}",
                null);
    }

    /**
     * Records a successful privileged account creation inside the caller's
     * transaction. The activation token is never accepted by this method.
     */
    public void recordManagedAccountCreatedInTransaction(
            UUID targetId, UUID actorId, String role, String status, boolean owner) {
        String after = "{\"outcome\":\"SUCCESS\",\"role\":" + jsonToken(role)
                + ",\"status\":" + jsonToken(status)
                + ",\"owner\":" + owner + "}";
        writeInCurrentTransaction(ACTION_ACCOUNT_CREATE, "USER", targetId, actorId, after);
    }

    /**
     * Records a managed profile update by changed field name only. Personal
     * values (names, phone, email) are deliberately not persisted in audit data.
     */
    public void recordManagedAccountProfileUpdatedInTransaction(
            UUID targetId, UUID actorId, Collection<String> changedFields) {
        String after = "{\"outcome\":\"SUCCESS\",\"fields\":" + jsonTokenArray(changedFields) + "}";
        writeInCurrentTransaction(
                ACTION_ACCOUNT_PROFILE_UPDATE, "USER", targetId, actorId, after);
    }

    /** Records an accepted account-status transition with before/after names. */
    public void recordAccountStatusChangedInTransaction(
            UUID targetId, UUID actorId, String fromStatus, String toStatus) {
        String before = "{\"outcome\":\"SUCCESS\",\"status\":" + jsonToken(fromStatus) + "}";
        String after = "{\"outcome\":\"SUCCESS\",\"status\":" + jsonToken(toStatus) + "}";
        writeInCurrentTransaction(
                ACTION_ACCOUNT_STATUS_CHANGED, "USER", targetId, actorId, before, after);
    }

    /** Records an accepted account-role transition with before/after names. */
    public void recordAccountRoleChangedInTransaction(
            UUID targetId, UUID actorId, String fromRole, String toRole) {
        String before = "{\"outcome\":\"SUCCESS\",\"role\":" + jsonToken(fromRole) + "}";
        String after = "{\"outcome\":\"SUCCESS\",\"role\":" + jsonToken(toRole) + "}";
        writeInCurrentTransaction(
                ACTION_ACCOUNT_ROLE_CHANGED, "USER", targetId, actorId, before, after);
    }

    /** Records an owner-capability grant or revocation with before/after state. */
    public void recordOwnerCapabilityChangedInTransaction(
            UUID targetId, UUID actorId, boolean beforeOwner, boolean afterOwner) {
        String before = "{\"outcome\":\"SUCCESS\",\"owner\":" + beforeOwner + "}";
        String after = "{\"outcome\":\"SUCCESS\",\"owner\":" + afterOwner + "}";
        writeInCurrentTransaction(
                ACTION_ACCOUNT_OWNER_CHANGED, "USER", targetId, actorId, before, after);
    }

    public void recordActivationReissuedInTransaction(UUID targetId, UUID actorId) {
        writeInCurrentTransaction("ACTIVATION_REISSUE", "USER", targetId, actorId,
                "{\"outcome\":\"SUCCESS\"}");
    }

    public void recordAccountEmailQueuedInTransaction(UUID userId) {
        writeInCurrentTransaction("ACCOUNT_EMAIL_REQUESTED", "USER", userId, userId, null);
    }

    public void recordAccountEmailOutcome(UUID userId, com.estatevista.email.BrevoEmailClient.Outcome outcome) {
        write("ACCOUNT_EMAIL_" + outcome.name(), "USER", userId, null, null, null);
    }

    public void recordBuyerPasswordUpdatedInTransaction(UUID userId, boolean established) {
        writeInCurrentTransaction(established ? "BUYER_PASSWORD_ESTABLISHED" : "BUYER_PASSWORD_RECOVERED",
                "USER", userId, userId, null);
    }

    /** Records a successful purpose-scoped account activation. */
    public void recordAccountActivatedInTransaction(UUID targetId) {
        String before = "{\"outcome\":\"SUCCESS\",\"status\":\"INACTIVE\"}";
        String after = "{\"outcome\":\"SUCCESS\",\"status\":\"ACTIVE\"}";
        writeInCurrentTransaction(
                ACTION_ACCOUNT_ACTIVATION, "USER", targetId, targetId, before, after);
    }

    /** Records an operator bootstrap or recovery grant. No token is accepted. */
    public void recordOperatorOwnerGrantInTransaction(
            UUID targetId, String mode) {
        String after = "{\"outcome\":\"SUCCESS\",\"owner\":true,\"mode\":" + jsonToken(mode) + "}";
        writeInCurrentTransaction(ACTION_OPERATOR_OWNER_GRANT, "USER", targetId, null, after);
    }

    /**
     * Records a rejected security-sensitive account operation. Only a fixed
     * operation name and a coarse reason are stored; no password, token, email,
     * or request body is accepted.
     */
    public void recordAccountOperationRejected(
            UUID actorId, UUID targetId, String operation, String reason) {
        String payload = "{\"outcome\":\"REJECTED\",\"operation\":" + jsonToken(operation)
                + ",\"reason\":" + jsonToken(reason) + "}";
        write(ACTION_ACCOUNT_OPERATION_REJECTED, "USER", targetId, actorId, payload, null);
    }

    /**
     * Records one authentication rate-limit rejection. The raw identity is
     * deliberately not passed here; only the internal scope is stored.
     */
    public void recordRateLimitRejected(String scope) {
        if (!markAudited(currentRequest(), "RATE_LIMIT")) {
            return;
        }
        write(ACTION_RATE_LIMIT_REJECTED, "AUTHENTICATION", null, currentActorId(),
                securityPayload("REJECTED", "RATE_LIMIT", safeScope(scope)), null);
    }

    /** Records a single CSRF validation failure for the current request. */
    public void recordCsrfFailure(HttpServletRequest request) {
        if (!markAudited(request, "CSRF")) {
            return;
        }
        write(ACTION_CSRF_FAILURE, "SECURITY", null, currentActorId(),
                securityPayload("DENIED", "INVALID_CSRF", null), request);
    }

    /**
     * Records a rejected Origin/Referer check on the CSRF-exempt registration
     * endpoint. It shares the CSRF request guard with token failures so one
     * request can never produce two CSRF-family audit rows.
     */
    public void recordOriginRejected(HttpServletRequest request) {
        if (!markAudited(request, "CSRF")) {
            return;
        }
        write(ACTION_CSRF_FAILURE, "SECURITY", null, currentActorId(),
                securityPayload("DENIED", "INVALID_ORIGIN", null), request);
    }

    /** Records a single authorization denial for the current request. */
    public void recordAccessDenied(HttpServletRequest request) {
        if (!markAudited(request, "ACCESS")) {
            return;
        }
        write(ACTION_ACCESS_DENIED, "SECURITY", null, currentActorId(),
                securityPayload("DENIED", "FORBIDDEN", null), request);
    }

    /**
     * Records a STOMP authorization failure. STOMP frames execute outside a
     * servlet request, so request ID and IP are unavailable; the actor is taken
     * only from the trusted handshake principal name.
     */
    public void recordWebSocketAuthFailure(String principalName, String destination) {
        write(ACTION_WS_AUTH_FAILURE, "SECURITY", null, parseActorId(principalName),
                securityPayload("DENIED", "FORBIDDEN", safeDestination(destination)), null);
    }

    /**
     * Records a Stage 7.2 WebSocket lifecycle, revocation or boundary event.
     * Only an actor UUID, an allowlisted reason/destination classification,
     * the outcome and a random correlation UUID are persisted. Session IDs,
     * cookies, CSRF tokens and message content are never accepted here.
     */
    public void recordWebSocketSecurityEvent(
            UUID actorId, String action, String reason, String destination, UUID correlationId) {
        String safeAction = action != null && action.matches("SECURITY_WS_[A-Z_]{1,40}")
                ? action : ACTION_WS_AUTH_FAILURE;
        String payload = "{\"outcome\":" + jsonToken(outcomeOf(action))
                + ",\"reason\":" + jsonToken(reason)
                + ",\"scope\":" + jsonToken(destinationScope(destination))
                + ",\"correlationId\":\"" + (correlationId == null ? UUID.randomUUID() : correlationId)
                + "\"}";
        write(safeAction, "SECURITY", correlationId, actorId, payload, null);
    }

    private static String outcomeOf(String action) {
        return ACTION_WS_SESSION_REVOKED.equals(action) ? "REVOKED" : "DENIED";
    }

    private void write(
            String action,
            String entityType,
            UUID entityId,
            UUID actorId,
            String afterData,
            HttpServletRequest request) {
        write(action, entityType, entityId, actorId, null, afterData, request);
    }

    private void write(
            String action,
            String entityType,
            UUID entityId,
            UUID actorId,
            String beforeData,
            String afterData,
            HttpServletRequest request) {
        try {
            transactionTemplate.executeWithoutResult(status ->
                    auditLogRepository.save(buildEntry(
                            action, entityType, entityId, actorId,
                            beforeData, afterData, request)));
        } catch (RuntimeException exception) {
            // Do not turn a valid operation or a genuine security rejection into
            // a different response merely because the audit sink failed. The
            // warning keeps the missing record non-silent and operator-visible.
            log.warn("Audit write failed action={} requestId={} error={}",
                    action, requestIdForLog(request), exception.getClass().getSimpleName());
        }
    }

    private void writeInCurrentTransaction(
            String action,
            String entityType,
            UUID entityId,
            UUID actorId,
            String afterData) {
        writeInCurrentTransaction(action, entityType, entityId, actorId, null, afterData);
    }

    private void writeInCurrentTransaction(
            String action,
            String entityType,
            UUID entityId,
            UUID actorId,
            String beforeData,
            String afterData) {
        // saveAndFlush makes an audit failure roll back the caller's metadata and
        // outbox transaction instead of leaving a silent divergence.
        auditLogRepository.saveAndFlush(buildEntry(
                action, entityType, entityId, actorId, beforeData, afterData, null));
    }

    private AuditLog buildEntry(
            String action,
            String entityType,
            UUID entityId,
            UUID actorId,
            String beforeData,
            String afterData,
            HttpServletRequest request) {
        HttpServletRequest effectiveRequest =
                request == null ? currentRequest() : request;
        AuditLog entry = new AuditLog();
        entry.setAction(action);
        entry.setEntityType(entityType);
        entry.setEntityId(entityId);
        entry.setBeforeData(beforeData);
        entry.setAfterData(afterData);
        entry.setRequestId(requestId(effectiveRequest));
        entry.setIpAddress(clientAddress(effectiveRequest));
        if (actorId != null) {
            User actor = userRepository.findById(actorId).orElse(null);
            entry.setActor(actor);
        }
        return entry;
    }

    private static String jsonUuid(UUID value) {
        return value == null ? "null" : "\"" + value + "\"";
    }

    private static String jsonToken(String value) {
        if (value == null || !value.matches("[A-Za-z0-9_-]{1,40}")) {
            return "\"UNKNOWN\"";
        }
        return "\"" + value + "\"";
    }

    private static String jsonTokenArray(Collection<String> values) {
        if (values == null || values.isEmpty()) {
            return "[]";
        }
        StringBuilder result = new StringBuilder("[");
        boolean first = true;
        for (String value : values) {
            if (!first) {
                result.append(',');
            }
            result.append(jsonToken(value));
            first = false;
        }
        return result.append(']').toString();
    }

    private static boolean markAudited(HttpServletRequest request, String event) {
        if (request == null) {
            return true;
        }
        String attribute = AUDITED_ATTRIBUTE_PREFIX + event;
        if (request.getAttribute(attribute) != null) {
            return false;
        }
        request.setAttribute(attribute, Boolean.TRUE);
        return true;
    }

    private static UUID currentActorId() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !authentication.isAuthenticated()) {
            return null;
        }
        return parseActorId(authentication.getName());
    }

    private static UUID parseActorId(String name) {
        if (name == null || name.isBlank() || "anonymousUser".equals(name)) {
            return null;
        }
        try {
            return UUID.fromString(name);
        } catch (IllegalArgumentException exception) {
            return null;
        }
    }

    private static String securityPayload(String outcome, String reason, String scope) {
        String actor = currentActorId() == null ? "ANONYMOUS" : "USER";
        StringBuilder payload = new StringBuilder(96)
                .append("{\"outcome\":\"").append(outcome)
                .append("\",\"reason\":\"").append(reason)
                .append("\",\"actor\":\"").append(actor).append('"');
        if (scope != null) {
            payload.append(",\"scope\":\"").append(scope).append('"');
        }
        return payload.append('}').toString();
    }

    private static String safeScope(String scope) {
        return scope != null && scope.matches("[a-z_]+") ? scope : "unknown";
    }

    /**
     * Maps a STOMP destination or lifecycle scope to a short audit-safe token.
     * Session-specific suffixes added by Spring are stripped so no identifier is
     * persisted, while the queue classification remains useful to operators.
     */
    private static String destinationScope(String destination) {
        if (destination == null || destination.isBlank()) {
            return "unknown";
        }
        if (destination.matches("[A-Za-z_]{1,40}")) {
            return destination;
        }
        if ("/app/chat.send".equals(destination)) {
            return "chat_send";
        }
        if (destination.startsWith("/user/queue/") || destination.startsWith("/queue/")) {
            String queue = destination.substring(destination.lastIndexOf('/') + 1);
            int suffix = queue.indexOf('-');
            if (suffix > 0) {
                queue = queue.substring(0, suffix);
            }
            return switch (queue) {
                case "messages", "notifications", "errors" -> queue;
                default -> "unknown";
            };
        }
        return "unknown";
    }

    private static String safeDestination(String destination) {
        return destination != null && destination.matches("/[A-Za-z0-9/_-]{1,80}")
                ? destination
                : "unknown";
    }

    private static String requestId(HttpServletRequest request) {
        String value = MDC.get(CorrelationIdFilter.MDC_KEY);
        if (value == null || value.isBlank()) {
            value = request == null ? null : request.getHeader(CorrelationIdFilter.HEADER);
        }
        return truncate(value);
    }

    private static String requestIdForLog(HttpServletRequest request) {
        String value = requestId(request);
        return value == null ? "-" : value;
    }

    private static String truncate(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        return value.length() > 100 ? value.substring(0, 100) : value;
    }

    private static InetAddress clientAddress(HttpServletRequest request) {
        if (request == null || request.getRemoteAddr() == null) {
            return null;
        }
        try {
            return InetAddress.getByName(request.getRemoteAddr());
        } catch (UnknownHostException exception) {
            // Never persist or log an unparsable raw address.
            return null;
        }
    }

    private static HttpServletRequest currentRequest() {
        if (!(RequestContextHolder.getRequestAttributes()
                instanceof ServletRequestAttributes attrs)) {
            return null;
        }
        return attrs.getRequest();
    }
}
