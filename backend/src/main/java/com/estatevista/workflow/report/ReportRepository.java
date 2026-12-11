package com.estatevista.workflow.report;

import java.time.Instant;
import java.util.Collection;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

interface ReportRepository extends JpaRepository<PropertyReport, UUID>, JpaSpecificationExecutor<PropertyReport> {
    boolean existsByBuyerIdAndPropertyIdAndStatusIn(
            UUID buyerId, UUID propertyId, Collection<PropertyReport.Status> statuses);

    long countByBuyerIdAndCreatedAtAfter(UUID buyerId, Instant threshold);
}
