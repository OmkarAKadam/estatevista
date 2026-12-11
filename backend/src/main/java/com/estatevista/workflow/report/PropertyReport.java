package com.estatevista.workflow.report;

import java.time.Instant;
import java.util.UUID;
import jakarta.persistence.*;

@Entity
@Table(name = "property_reports")
public class PropertyReport {
    public enum Category {
        MISLEADING_INFORMATION, FRAUDULENT_LISTING, INAPPROPRIATE_IMAGES,
        DUPLICATE_LISTING, NO_LONGER_AVAILABLE, INCORRECT_LOCATION, OTHER
    }
    public enum Status { PENDING, UNDER_REVIEW, RESOLVED, DISMISSED }
    public enum Outcome { RESOLVED, DISMISSED, WARNING, UNPUBLISHED }

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    UUID id;
    @Column(nullable = false)
    UUID propertyId;
    @Column(nullable = false)
    UUID buyerId;
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 32)
    Category category;
    @Column(length = 1000)
    String description;
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    Status status;
    @Enumerated(EnumType.STRING)
    @Column(length = 20)
    Outcome outcome;
    @Column(length = 500)
    String resolutionReason;
    Instant reviewedAt;
    Instant resolvedAt;
    @Column(nullable = false)
    Instant createdAt;
    @Column(nullable = false)
    Instant updatedAt;

    protected PropertyReport() {}

    boolean terminal() {
        return status == Status.RESOLVED || status == Status.DISMISSED;
    }
}
