package com.estatevista.workflow.visit;

import java.time.*;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.UUID;

import com.estatevista.authorization.*;
import com.estatevista.common.exception.ApiException;
import com.estatevista.common.exception.ErrorCode;
import com.estatevista.notification.service.WorkflowNotifications;
import com.estatevista.property.dto.PagedResponse;
import com.estatevista.property.entity.Property;
import com.estatevista.property.entity.PropertyStatus;
import com.estatevista.property.repository.PropertyRepository;
import com.estatevista.user.entity.AccountStatus;
import com.estatevista.user.entity.User;
import com.estatevista.workflow.WorkflowSupport;
import com.estatevista.workflow.WorkflowAvailabilityChanged;

import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import jakarta.persistence.criteria.Predicate;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.springframework.context.event.EventListener;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import static com.estatevista.workflow.visit.VisitService.Action.*;
import static com.estatevista.workflow.visit.PropertyVisit.Status.*;

@Service
@Transactional
public class VisitService {
    static final ZoneId IST = ZoneId.of("Asia/Kolkata");
    static final Duration DURATION = Duration.ofMinutes(30);
    private static final EnumSet<PropertyVisit.Status> OUTSTANDING =
            EnumSet.of(PENDING, CONFIRMED, RESCHEDULE_PROPOSED);

    public enum Action { CONFIRM, DECLINE, PROPOSE, ACCEPT, CANCEL, COMPLETE }
    public record Create(@NotNull LocalDate date, @NotNull LocalTime time, @Size(max = 500) String message) {}
    public record Change(@NotNull Action action, LocalDate date, LocalTime time,
            @Size(max = 500) String reason, Instant expectedProposedAt) {
        public Change(Action action, LocalDate date, LocalTime time, String reason) {
            this(action, date, time, reason, null);
        }
    }
    public record View(UUID id, UUID propertyId, String propertyTitle, UUID buyerId, UUID agentId,
            PropertyVisit.Status status, Instant requestedAt, Instant proposedAt, Instant scheduledAt,
            String message, String reason, Instant createdAt, Instant updatedAt, boolean expired,
            List<Action> actions) {}

    private final VisitRepository visits;
    private final PropertyRepository properties;
    private final AccountAuthorizationService accounts;
    private final WorkflowNotifications notifications;
    private final EntityManager entityManager;

    public VisitService(VisitRepository visits, PropertyRepository properties, AccountAuthorizationService accounts,
            WorkflowNotifications notifications, EntityManager entityManager) {
        this.visits = visits;
        this.properties = properties;
        this.accounts = accounts;
        this.notifications = notifications;
        this.entityManager = entityManager;
    }

    public View create(Authentication authentication, UUID propertyId, Create request) {
        AuthenticatedAccount actor = accounts.requireActive(authentication);
        accounts.requireRole(actor, PlatformRole.BUYER);
        Property property = lockProperty(propertyId);
        UUID agentId = property.getPrimaryAgent() == null ? null : property.getPrimaryAgent().getId();
        if (agentId == null || property.getStatus() != PropertyStatus.PUBLISHED) {
            throw notFound();
        }
        lockParticipants(actor.id(), agentId);
        accounts.requireRole(accounts.requireActive(authentication), PlatformRole.BUYER);
        requireEligible(property, actor.id(), agentId);
        Instant now = Instant.now();
        Instant requested = schedule(request.date(), request.time(), now);

        for (PropertyVisit previous : visits.findByPropertyIdAndBuyerIdAndStatusIn(propertyId, actor.id(), OUTSTANDING)) {
            if (!previous.expired(now)) {
                throw conflict("An active visit already exists for this property");
            }
            cancel(previous, null, "The previous schedule expired", now);
        }
        visits.flush();

        PropertyVisit visit = new PropertyVisit();
        visit.propertyId = propertyId;
        visit.buyerId = actor.id();
        visit.agentId = agentId;
        visit.requestedAt = requested;
        visit.message = WorkflowSupport.text(request.message());
        visit.status = PENDING;
        visit.createdAt = now;
        visit.updatedAt = now;
        visits.save(visit);
        notify(visit, agentId, "REQUESTED", "New visit request");
        return view(visit, actor.role(), now);
    }

    @Transactional(readOnly = true)
    public PagedResponse<View> list(Authentication authentication, int page, int size,
            PropertyVisit.Status status, UUID propertyId) {
        AuthenticatedAccount actor = accounts.requireActive(authentication);
        Instant now = Instant.now();
        return PagedResponse.of(visits.findAll((root, query, cb) -> {
            List<Predicate> filters = new ArrayList<>();
            switch (actor.role()) {
                case BUYER -> filters.add(cb.equal(root.get("buyerId"), actor.id()));
                case AGENT -> {
                    filters.add(cb.equal(root.get("agentId"), actor.id()));
                    var property = query.subquery(UUID.class);
                    var listing = property.from(Property.class);
                    property.select(listing.get("id")).where(cb.equal(listing.get("id"), root.get("propertyId")),
                            cb.equal(listing.get("primaryAgent").get("id"), actor.id()));
                    filters.add(cb.exists(property));
                }
                case ADMIN -> { }
            }
            if (status != null) filters.add(cb.equal(root.get("status"), status));
            if (propertyId != null) filters.add(cb.equal(root.get("propertyId"), propertyId));
            return cb.and(filters.toArray(Predicate[]::new));
        }, WorkflowSupport.page(page, size)).map(visit -> view(visit, actor.role(), now)));
    }

    @Transactional(readOnly = true)
    public View get(Authentication authentication, UUID id) {
        var actor = accounts.requireActive(authentication);
        PropertyVisit visit = visits.findById(id).orElseThrow(VisitService::notFound);
        requireAccess(actor, visit);
        return view(visit, actor.role(), Instant.now());
    }

    public View change(Authentication authentication, UUID id, Change request) {
        var actor = accounts.requireActive(authentication);
        PropertyVisit visit = visits.findById(id).orElseThrow(VisitService::notFound);
        requireAccess(actor, visit);
        Property property = lockProperty(visit.propertyId);
        lockParticipants(visit.buyerId, visit.agentId);
        actor = accounts.requireActive(authentication);
        entityManager.refresh(visit, LockModeType.PESSIMISTIC_WRITE);
        requireAccess(actor, visit);
        Instant now = Instant.now();
        Action action = request.action();
        if (!actions(visit, actor.role(), now).contains(action)) {
            throw conflict("This visit action is unavailable");
        }
        if (action != CANCEL) {
            requireEligible(property, visit.buyerId, visit.agentId);
        }
        if (action != PROPOSE && (request.date() != null || request.time() != null)) {
            throw badRequest("Date and time apply only to a proposal");
        }
        if (action != DECLINE && action != CANCEL && WorkflowSupport.text(request.reason()) != null) {
            throw badRequest("A reason applies only to declining or cancelling");
        }
        switch (action) {
            case CONFIRM, ACCEPT -> {
                Instant start = action == CONFIRM ? visit.requestedAt : visit.proposedAt;
                if (action == ACCEPT && !start.equals(request.expectedProposedAt())) {
                    throw conflict("The proposed time changed. Refresh the visit and review the current proposal.");
                }
                validateSchedule(start, now);
                if (visits.existsByAgentIdAndStatusAndScheduledAtGreaterThanAndScheduledAtLessThan(
                        visit.agentId, CONFIRMED, start.minus(DURATION), start.plus(DURATION))) {
                    throw conflict("The agent already has a confirmed visit during this time");
                }
                visit.scheduledAt = start;
                transition(visit, CONFIRMED, now);
                notify(visit, action == CONFIRM ? visit.buyerId : visit.agentId,
                        action == CONFIRM ? "CONFIRMED" : "ACCEPTED",
                        action == CONFIRM ? "Visit confirmed" : "Alternative visit schedule accepted");
            }
            case PROPOSE -> {
                Instant alternative = schedule(request.date(), request.time(), now);
                Instant current = switch (visit.status) {
                    case RESCHEDULE_PROPOSED -> visit.proposedAt;
                    case CONFIRMED -> visit.scheduledAt;
                    default -> visit.requestedAt;
                };
                if (alternative.equals(current)) throw badRequest("Choose a different visit time");
                visit.proposedAt = alternative;
                transition(visit, RESCHEDULE_PROPOSED, now);
                notify(visit, visit.buyerId, "PROPOSED", "Alternative visit schedule proposed");
            }
            case DECLINE -> {
                visit.reason = WorkflowSupport.text(request.reason());
                if (visit.reason == null) throw badRequest("A decline reason is required");
                transition(visit, DECLINED, now);
                notify(visit, visit.buyerId, "DECLINED", "Visit declined");
            }
            case CANCEL -> cancel(visit, actor.id(), WorkflowSupport.text(request.reason()), now);
            case COMPLETE -> {
                transition(visit, COMPLETED, now);
                notify(visit, visit.buyerId, "COMPLETED", "Visit completed");
            }
        }
        return view(visit, actor.role(), now);
    }

    @EventListener
    public void cancelUnavailable(WorkflowAvailabilityChanged event) {
        var query = entityManager.createQuery("""
                select v from PropertyVisit v where v.status in :status
                  and (:propertyId is null or v.propertyId = :propertyId)
                  and (:accountId is null or v.buyerId = :accountId or v.agentId = :accountId)
                order by v.id
                """, PropertyVisit.class);
        var affected = query.setParameter("status", OUTSTANDING)
                .setParameter("propertyId", event.propertyId())
                .setParameter("accountId", event.accountId())
                .setLockMode(LockModeType.PESSIMISTIC_WRITE).getResultList();
        Instant now = Instant.now();
        for (PropertyVisit visit : affected) {
            cancel(visit, event.accountId(), event.reason(), now);
        }
    }

    private void cancel(PropertyVisit visit, UUID participant, String reason, Instant now) {
        visit.reason = reason;
        transition(visit, CANCELLED, now);
        if (!visit.buyerId.equals(participant)) {
            notify(visit, visit.buyerId, "CANCELLED", "Visit cancelled");
        }
        if (!visit.agentId.equals(participant)) {
            notify(visit, visit.agentId, "CANCELLED", "Visit cancelled");
        }
    }

    private void notify(PropertyVisit visit, UUID recipient, String event, String title) {
        if (entityManager.find(User.class, recipient).getAccountStatus() == AccountStatus.ACTIVE) {
            notifications.send(recipient, "VISIT_" + event, title, "Open Visits to review the details.",
                    "PROPERTY_VISIT", visit.id, "visit:" + visit.id + ":" + visit.revision + ":" + event);
        }
    }

    private static void transition(PropertyVisit visit, PropertyVisit.Status status, Instant now) {
        visit.status = status;
        visit.revision++;
        visit.updatedAt = now;
    }

    private View view(PropertyVisit visit, PlatformRole role, Instant now) {
        return new View(visit.id, visit.propertyId, entityManager.find(Property.class, visit.propertyId).getTitle(),
                visit.buyerId, visit.agentId, visit.status, visit.requestedAt, visit.proposedAt, visit.scheduledAt,
                visit.message, visit.reason, visit.createdAt, visit.updatedAt, visit.expired(now),
                actions(visit, role, now));
    }

    private static List<Action> actions(PropertyVisit visit, PlatformRole role, Instant now) {
        if (!visit.outstanding()) return List.of();
        List<Action> actions = new ArrayList<>();
        actions.add(CANCEL);
        if (role == PlatformRole.BUYER && visit.status == RESCHEDULE_PROPOSED && bookable(visit.proposedAt, now)) {
            actions.add(ACCEPT);
        }
        if (role == PlatformRole.AGENT) {
            switch (visit.status) {
                case PENDING -> {
                    if (bookable(visit.requestedAt, now)) actions.add(CONFIRM);
                    actions.add(DECLINE);
                    actions.add(PROPOSE);
                }
                case RESCHEDULE_PROPOSED -> {
                    actions.add(DECLINE);
                    actions.add(PROPOSE);
                }
                case CONFIRMED -> {
                    if (now.isBefore(visit.scheduledAt)) actions.add(PROPOSE);
                    if (!now.isBefore(visit.scheduledAt.plus(DURATION))) actions.add(COMPLETE);
                }
                default -> { }
            }
        }
        return List.copyOf(actions);
    }

    private void requireAccess(AuthenticatedAccount actor, PropertyVisit visit) {
        boolean allowed = switch (actor.role()) {
            case BUYER -> actor.id().equals(visit.buyerId);
            case AGENT -> actor.id().equals(visit.agentId) && assigned(entityManager.find(Property.class, visit.propertyId), actor.id());
            case ADMIN -> true;
        };
        if (!allowed) throw notFound();
    }

    private void requireEligible(Property property, UUID buyerId, UUID agentId) {
        if (property.getStatus() != PropertyStatus.PUBLISHED || !assigned(property, agentId)
                || !activeRole(buyerId, PlatformRole.BUYER) || !activeRole(agentId, PlatformRole.AGENT)) {
            throw conflict("The property or a participant is unavailable for visits");
        }
    }

    private static boolean assigned(Property property, UUID agentId) {
        return property.getPrimaryAgent() != null && agentId.equals(property.getPrimaryAgent().getId());
    }

    private boolean activeRole(UUID id, PlatformRole role) {
        User user = entityManager.find(User.class, id);
        return user.getAccountStatus() == AccountStatus.ACTIVE && role.name().equals(user.getRole().getName());
    }

    private void lockParticipants(UUID buyer, UUID agent) {
        for (UUID id : List.of(buyer, agent).stream().sorted().toList()) {
            User user = entityManager.find(User.class, id);
            entityManager.refresh(user, LockModeType.PESSIMISTIC_WRITE);
        }
    }

    private Property lockProperty(UUID id) {
        Property property = properties.findByIdForUpdate(id).orElseThrow(VisitService::notFound);
        entityManager.refresh(property, LockModeType.PESSIMISTIC_WRITE);
        return property;
    }

    static Instant schedule(LocalDate date, LocalTime time, Instant now) {
        if (date == null || time == null || time.getSecond() != 0 || time.getNano() != 0
                || time.isBefore(LocalTime.of(9, 0)) || time.isAfter(LocalTime.of(18, 30))) {
            throw badRequest("Choose a minute between 09:00 and 18:30 IST");
        }
        Instant start = date.atTime(time).atZone(IST).toInstant();
        validateSchedule(start, now);
        return start;
    }

    private static boolean bookable(Instant start, Instant now) {
        return !start.isBefore(now.plus(Duration.ofHours(2))) && !start.isAfter(now.plus(Duration.ofDays(30)));
    }

    private static void validateSchedule(Instant start, Instant now) {
        if (!bookable(start, now)) throw badRequest("Choose a time from 2 hours to 30 days ahead");
    }

    private static ApiException notFound() {
        return new ApiException(ErrorCode.NOT_FOUND, "Visit or property not found");
    }

    private static ApiException conflict(String message) {
        return new ApiException(ErrorCode.CONFLICT, message);
    }

    private static ApiException badRequest(String message) {
        return new ApiException(ErrorCode.BAD_REQUEST, message);
    }
}
