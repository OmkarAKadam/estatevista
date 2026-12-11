package com.estatevista.workflow.report;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import com.estatevista.audit.AuditEventService;
import com.estatevista.authorization.AccountAuthorizationService;
import com.estatevista.authorization.PlatformRole;
import com.estatevista.common.exception.ApiException;
import com.estatevista.common.exception.ErrorCode;
import com.estatevista.notification.service.WorkflowNotifications;
import com.estatevista.property.PropertyService;
import com.estatevista.property.dto.PagedResponse;
import com.estatevista.property.dto.PropertyStatusChangeRequest;
import com.estatevista.property.entity.Property;
import com.estatevista.property.entity.PropertyStatus;
import com.estatevista.property.repository.PropertyRepository;
import com.estatevista.user.entity.AccountStatus;
import com.estatevista.user.entity.User;
import com.estatevista.user.repository.UserRepository;
import com.estatevista.workflow.WorkflowSupport;

import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import jakarta.persistence.criteria.Predicate;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
public class ReportService {
    public enum Action { REVIEW, RESOLVE, DISMISS, WARN, UNPUBLISH }
    public record Create(@NotNull PropertyReport.Category category, @Size(max = 1000) String description) {}
    public record Change(@NotNull Action action, @Size(max = 500) String reason) {}
    public record View(UUID id, UUID propertyId, String propertyTitle, PropertyStatus propertyStatus,
            PropertyReport.Category category, String description, PropertyReport.Status status,
            PropertyReport.Outcome outcome, String resolutionReason, Instant createdAt, Instant reviewedAt,
            Instant resolvedAt, Reporter reporter, List<Action> actions) {}
    public record Reporter(UUID id, String displayName) {}

    private final ReportRepository reports;
    private final PropertyRepository properties;
    private final PropertyService propertyService;
    private final AccountAuthorizationService accounts;
    private final UserRepository users;
    private final WorkflowNotifications notifications;
    private final AuditEventService audit;
    private final EntityManager entityManager;

    public ReportService(ReportRepository reports, PropertyRepository properties, PropertyService propertyService,
            AccountAuthorizationService accounts, UserRepository users, WorkflowNotifications notifications,
            AuditEventService audit, EntityManager entityManager) {
        this.reports = reports;
        this.properties = properties;
        this.propertyService = propertyService;
        this.accounts = accounts;
        this.users = users;
        this.notifications = notifications;
        this.audit = audit;
        this.entityManager = entityManager;
    }

    public View create(Authentication authentication, UUID propertyId, Create request) {
        var buyer = accounts.requireActive(authentication);
        accounts.requireRole(buyer, PlatformRole.BUYER);
        Property property = properties.findByIdForUpdate(propertyId).orElseThrow(ReportService::notFound);
        if (property.getStatus() != PropertyStatus.PUBLISHED) throw notFound();

        // The buyer row serializes quota checks across different properties.
        entityManager.refresh(entityManager.find(User.class, buyer.id()), LockModeType.PESSIMISTIC_WRITE);
        accounts.requireRole(accounts.requireActive(authentication), PlatformRole.BUYER);
        String description = WorkflowSupport.text(request.description());
        if (request.category() == PropertyReport.Category.OTHER && description == null) {
            throw new ApiException(ErrorCode.BAD_REQUEST, "A description is required for Other");
        }
        if (reports.existsByBuyerIdAndPropertyIdAndStatusIn(buyer.id(), propertyId,
                List.of(PropertyReport.Status.PENDING, PropertyReport.Status.UNDER_REVIEW))) {
            throw conflict("An active report already exists for this property");
        }
        Instant now = Instant.now();
        if (reports.countByBuyerIdAndCreatedAtAfter(buyer.id(), now.minus(Duration.ofDays(1))) >= 5) {
            throw new ApiException(ErrorCode.TOO_MANY_REQUESTS, "You may submit up to five reports in 24 hours");
        }
        PropertyReport report = new PropertyReport();
        report.propertyId = propertyId;
        report.buyerId = buyer.id();
        report.category = request.category();
        report.description = description;
        report.status = PropertyReport.Status.PENDING;
        report.createdAt = now;
        report.updatedAt = now;
        reports.save(report);
        for (UUID admin : users.findIdsByRoleAndStatus("ADMIN", AccountStatus.ACTIVE)) {
            notify(report, admin, "SUBMITTED", "New property report", "PROPERTY_REPORT", report.id);
        }
        return view(report, false);
    }

    @Transactional(readOnly = true)
    public PagedResponse<View> list(Authentication authentication, boolean admin, int page, int size,
            PropertyReport.Status status, PropertyReport.Category category, UUID propertyId, Instant from, Instant to) {
        var actor = accounts.requireActive(authentication);
        accounts.requireRole(actor, admin ? PlatformRole.ADMIN : PlatformRole.BUYER);
        WorkflowSupport.dates(from, to);
        return PagedResponse.of(reports.findAll((root, query, cb) -> {
            List<Predicate> filters = new ArrayList<>();
            if (!admin) filters.add(cb.equal(root.get("buyerId"), actor.id()));
            if (status != null) filters.add(cb.equal(root.get("status"), status));
            if (category != null) filters.add(cb.equal(root.get("category"), category));
            if (propertyId != null) filters.add(cb.equal(root.get("propertyId"), propertyId));
            if (from != null) filters.add(cb.greaterThanOrEqualTo(root.get("createdAt"), from));
            if (to != null) filters.add(cb.lessThan(root.get("createdAt"), to));
            return cb.and(filters.toArray(Predicate[]::new));
        }, WorkflowSupport.page(page, size)).map(report -> view(report, admin)));
    }

    @Transactional(readOnly = true)
    public View get(Authentication authentication, UUID id, boolean admin) {
        var actor = accounts.requireActive(authentication);
        accounts.requireRole(actor, admin ? PlatformRole.ADMIN : PlatformRole.BUYER);
        PropertyReport report = reports.findById(id).orElseThrow(ReportService::notFound);
        if (!admin && !report.buyerId.equals(actor.id())) throw notFound();
        return view(report, admin);
    }

    public View change(Authentication authentication, UUID id, Change request) {
        var actor = accounts.requireActive(authentication);
        accounts.requireRole(actor, PlatformRole.ADMIN);
        PropertyReport report = reports.findById(id).orElseThrow(ReportService::notFound);
        Property property = properties.findByIdForUpdate(report.propertyId).orElseThrow(ReportService::notFound);
        entityManager.refresh(report, LockModeType.PESSIMISTIC_WRITE);
        var before = report.status;
        Action action = request.action();
        if (report.terminal() || (action == Action.REVIEW && before != PropertyReport.Status.PENDING)) {
            throw conflict("This report action is unavailable");
        }
        String reason = WorkflowSupport.text(request.reason());
        if (action != Action.REVIEW && reason == null) {
            throw new ApiException(ErrorCode.BAD_REQUEST, "A resolution reason is required");
        }

        Instant now = Instant.now();
        if (action == Action.REVIEW) {
            report.status = PropertyReport.Status.UNDER_REVIEW;
            report.reviewedAt = now;
        } else {
            var outcome = switch (action) {
                case RESOLVE -> PropertyReport.Outcome.RESOLVED;
                case DISMISS -> PropertyReport.Outcome.DISMISSED;
                case WARN -> PropertyReport.Outcome.WARNING;
                case UNPUBLISH -> PropertyReport.Outcome.UNPUBLISHED;
                default -> throw new IllegalStateException("Unsupported resolution");
            };
            if (action == Action.UNPUBLISH) {
                if (property.getStatus() != PropertyStatus.PUBLISHED) {
                    throw conflict("The property is already unavailable. Resolve the report without unpublishing it.");
                }
                PropertyStatusChangeRequest status = new PropertyStatusChangeRequest();
                status.setStatus(PropertyStatus.UNAVAILABLE.name());
                propertyService.changeStatus(property.getId(), authentication, status);
            }
            User agent = property.getPrimaryAgent();
            if (action == Action.WARN && (agent == null || agent.getAccountStatus() != AccountStatus.ACTIVE
                    || !PlatformRole.AGENT.name().equals(agent.getRole().getName()))) {
                throw conflict("No active responsible agent can receive a warning");
            }
            if (agent != null && (action == Action.WARN || action == Action.UNPUBLISH)
                    && agent.getAccountStatus() == AccountStatus.ACTIVE) {
                notify(report, agent.getId(), action == Action.WARN ? "WARNING" : "UNPUBLISHED",
                        action == Action.WARN ? "Property moderation warning" : "Property unpublished",
                        "PROPERTY", property.getId());
            }
            report.outcome = outcome;
            report.status = action == Action.DISMISS ? PropertyReport.Status.DISMISSED : PropertyReport.Status.RESOLVED;
            report.resolvedAt = now;
            report.resolutionReason = reason;
            notify(report, report.buyerId, report.status.name(),
                    action == Action.DISMISS ? "Property report dismissed" : "Property report resolved",
                    "PROPERTY_REPORT", report.id);
        }
        report.updatedAt = now;
        audit.recordModerationInTransaction(actor.id(), report.id, property.getId(), action.name(),
                before.name(), report.status.name(), report.outcome == null ? null : report.outcome.name(), reason);
        return view(report, true);
    }

    private View view(PropertyReport report, boolean admin) {
        Property property = entityManager.find(Property.class, report.propertyId);
        Reporter reporter = null;
        List<Action> actions = new ArrayList<>();
        if (admin) {
            User buyer = entityManager.find(User.class, report.buyerId);
            reporter = new Reporter(buyer.getId(), buyer.getFirstName() + " " + buyer.getLastName());
            if (!report.terminal()) {
                if (report.status == PropertyReport.Status.PENDING) actions.add(Action.REVIEW);
                actions.addAll(List.of(Action.RESOLVE, Action.DISMISS));
                User agent = property.getPrimaryAgent();
                if (agent != null && agent.getAccountStatus() == AccountStatus.ACTIVE
                        && PlatformRole.AGENT.name().equals(agent.getRole().getName())) actions.add(Action.WARN);
                if (property.getStatus() == PropertyStatus.PUBLISHED) actions.add(Action.UNPUBLISH);
            }
        }
        return new View(report.id, report.propertyId, property.getTitle(), property.getStatus(), report.category,
                report.description, report.status, report.outcome, report.resolutionReason, report.createdAt,
                report.reviewedAt, report.resolvedAt, reporter, List.copyOf(actions));
    }

    private void notify(PropertyReport report, UUID recipient, String event, String title, String resource, UUID id) {
        // Agent notices carry only the listing reference and a fixed message.
        notifications.send(recipient, "REPORT_" + event, title, "Sign in to EstateVista to review the update.",
                resource, id, "report:" + report.id + ":" + event);
    }

    private static ApiException notFound() {
        return new ApiException(ErrorCode.NOT_FOUND, "Report or property not found");
    }

    private static ApiException conflict(String message) {
        return new ApiException(ErrorCode.CONFLICT, message);
    }
}
