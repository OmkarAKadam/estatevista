package com.estatevista.audit;

import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import com.estatevista.admin.service.OwnerAuthorizationService;
import com.estatevista.audit.entity.AuditLog;
import com.estatevista.audit.repository.AuditLogRepository;
import com.estatevista.authorization.AccountAuthorizationService;
import com.estatevista.authorization.PlatformRole;
import com.estatevista.common.exception.ApiException;
import com.estatevista.common.exception.ErrorCode;
import com.estatevista.property.dto.PagedResponse;
import com.estatevista.workflow.WorkflowSupport;

import jakarta.persistence.criteria.Predicate;
import org.springframework.security.core.Authentication;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@RestController
@RequestMapping("/api/v1/admin/audit-history")
@Transactional(readOnly = true)
public class AuditHistoryController {
    public enum Scope { ADMINISTRATIVE, SECURITY }
    public record Entry(UUID id, UUID actorId, String actorName, String action, String entityType, UUID entityId,
            Instant createdAt, Map<String, String> context) {}

    private static final Set<String> CONTEXT_VALUES = Set.of(
            "PENDING", "UNDER_REVIEW", "RESOLVED", "DISMISSED", "WARNING", "UNPUBLISHED",
            "DRAFT", "PUBLISHED", "UNAVAILABLE", "ARCHIVED", "SOLD", "RENTED",
            "NEW", "IN_PROGRESS", "CLOSED", "SUCCESS", "REJECTED", "ACCEPTED",
            "ACTIVE", "INACTIVE", "SUSPENDED", "ADMIN", "AGENT", "BUYER");
    private static final Set<String> TOKEN_FIELDS = Set.of(
            "fromStatus", "toStatus", "status", "outcome", "result", "role");
    private static final Set<String> ID_FIELDS = Set.of("propertyId", "primaryAgentId", "previousImageId");

    private final AuditLogRepository logs;
    private final AccountAuthorizationService accounts;
    private final OwnerAuthorizationService owners;
    private final ObjectMapper json;

    public AuditHistoryController(AuditLogRepository logs, AccountAuthorizationService accounts,
            OwnerAuthorizationService owners, ObjectMapper json) {
        this.logs = logs;
        this.accounts = accounts;
        this.owners = owners;
        this.json = json;
    }

    @GetMapping
    public PagedResponse<Entry> history(Authentication authentication,
            @RequestParam(defaultValue = "ADMINISTRATIVE") Scope scope,
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size,
            @RequestParam(required = false) UUID actorId, @RequestParam(required = false) String action,
            @RequestParam(required = false) String entityType, @RequestParam(required = false) Instant from,
            @RequestParam(required = false) Instant to) {
        var actor = accounts.requireActive(authentication);
        accounts.requireRole(actor, PlatformRole.ADMIN);
        boolean owner = owners.findUsableOwner(actor.id()).isPresent();
        if (scope == Scope.SECURITY && !owner) owners.requireUsableOwner(actor.id());
        token(action, 100);
        token(entityType, 80);
        WorkflowSupport.dates(from, to);
        return PagedResponse.of(logs.findAll((root, query, cb) -> {
            var filters = new ArrayList<Predicate>();
            var event = root.<String>get("action");
            if (scope == Scope.SECURITY) {
                filters.add(cb.or(cb.like(event, "AUTH!_%", '!'), cb.like(event, "SECURITY!_%", '!'),
                        cb.like(event, "SESSION!_%", '!'), cb.like(event, "BUYER!_PASSWORD!_%", '!'),
                        cb.equal(event, "ACCOUNT_OPERATION_REJECTED"), cb.equal(event, "ACCOUNT_EMAIL_REQUESTED")));
            } else {
                Predicate platform = cb.or(cb.like(event, "PROPERTY!_%", '!'), cb.like(event, "REPORT!_%", '!'),
                        cb.equal(event, "INQUIRY_STATUS_CHANGED"));
                if (owner) {
                    platform = cb.or(platform, event.in("ACCOUNT_CREATE", "ACCOUNT_PROFILE_UPDATE",
                            "ACCOUNT_STATUS_CHANGED", "ACCOUNT_ROLE_CHANGED", "ACCOUNT_OWNER_CHANGED",
                            "ACCOUNT_ACTIVATION", "OPERATOR_OWNER_GRANT", "ACTIVATION_REISSUE"));
                }
                filters.add(platform);
            }
            if (actorId != null) filters.add(cb.equal(root.get("actor").get("id"), actorId));
            if (action != null) filters.add(cb.equal(event, action));
            if (entityType != null) filters.add(cb.equal(root.get("entityType"), entityType));
            if (from != null) filters.add(cb.greaterThanOrEqualTo(root.get("createdAt"), from));
            if (to != null) filters.add(cb.lessThan(root.get("createdAt"), to));
            return cb.and(filters.toArray(Predicate[]::new));
        }, WorkflowSupport.page(page, size)).map(this::project));
    }

    private Entry project(AuditLog row) {
        var actor = row.getActor();
        var context = new LinkedHashMap<String, String>();
        appendContext(row.getBeforeData(), context);
        appendContext(row.getAfterData(), context);
        return new Entry(row.getId(), actor == null ? null : actor.getId(),
                actor == null ? null : actor.getFirstName() + " " + actor.getLastName(), row.getAction(),
                row.getEntityType(), row.getEntityId(), row.getCreatedAt(), Map.copyOf(context));
    }

    private void appendContext(String payload, Map<String, String> context) {
        if (payload == null) return;
        JsonNode data = json.readTree(payload);
        for (String key : TOKEN_FIELDS) {
            String value = data.path(key).asText("");
            if (CONTEXT_VALUES.contains(value)) context.put(key, value);
        }
        for (String key : ID_FIELDS) {
            String value = data.path(key).asText("");
            if (value.matches("[0-9a-fA-F]{8}(-[0-9a-fA-F]{4}){3}-[0-9a-fA-F]{12}")) context.put(key, value);
        }
    }

    private static void token(String filter, int max) {
        if (filter != null && (filter.length() > max || !filter.matches("[A-Z][A-Z0-9_]*"))) {
            throw new ApiException(ErrorCode.BAD_REQUEST, "Invalid audit filter");
        }
    }
}
