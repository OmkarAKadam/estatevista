package com.estatevista.workflow.visit;

import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.*;

@Entity
@Table(name = "property_visits")
public class PropertyVisit {
    public enum Status { PENDING, CONFIRMED, RESCHEDULE_PROPOSED, DECLINED, CANCELLED, COMPLETED }

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    UUID id;
    @Column(nullable = false)
    UUID propertyId;
    @Column(nullable = false)
    UUID buyerId;
    @Column(nullable = false)
    UUID agentId;
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 24)
    Status status;
    @Column(nullable = false)
    Instant requestedAt;
    Instant proposedAt;
    Instant scheduledAt;
    @Column(length = 500)
    String message;
    @Column(length = 500)
    String reason;
    @Column(nullable = false)
    int revision;
    @Column(nullable = false)
    Instant createdAt;
    @Column(nullable = false)
    Instant updatedAt;

    protected PropertyVisit() {}

    boolean outstanding() {
        return status == Status.PENDING || status == Status.RESCHEDULE_PROPOSED || status == Status.CONFIRMED;
    }

    boolean expired(Instant now) {
        return switch (status) {
            case PENDING -> !requestedAt.isAfter(now);
            case RESCHEDULE_PROPOSED -> !proposedAt.isAfter(now);
            default -> false;
        };
    }
}
