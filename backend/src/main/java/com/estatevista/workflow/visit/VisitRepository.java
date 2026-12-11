package com.estatevista.workflow.visit;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

interface VisitRepository extends JpaRepository<PropertyVisit, UUID>, JpaSpecificationExecutor<PropertyVisit> {
    List<PropertyVisit> findByPropertyIdAndStatusIn(UUID propertyId, Collection<PropertyVisit.Status> status);
    List<PropertyVisit> findByPropertyIdAndBuyerIdAndStatusIn(
            UUID propertyId, UUID buyerId, Collection<PropertyVisit.Status> status);
    boolean existsByAgentIdAndStatusAndScheduledAtGreaterThanAndScheduledAtLessThan(
            UUID agentId, PropertyVisit.Status status, Instant from, Instant to);
}
