package com.estatevista.property.repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import com.estatevista.dashboard.repository.PropertyStatusCountProjection;
import com.estatevista.property.entity.Property;
import com.estatevista.property.entity.PropertyStatus;

import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/**
 * Persistence access for property listings.
 */
public interface PropertyRepository
        extends JpaRepository<Property, UUID>, JpaSpecificationExecutor<Property> {

    @Override
    @EntityGraph(attributePaths = {"primaryAgent", "primaryAgent.role"})
    Page<Property> findAll(Specification<Property> spec, Pageable pageable);

    /** Single-query visibility check for public detail reads. */
    Optional<Property> findByIdAndStatus(UUID id, PropertyStatus status);

    /** Supports bounded, server-generated slug collision retries. */
    boolean existsBySlug(String slug);

    /** Serializes image-count and primary-image mutations for one property. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select p from Property p where p.id = :id")
    Optional<Property> findByIdForUpdate(@Param("id") UUID id);

    /** Current-state property counters used by dashboards. */
    long countByStatus(PropertyStatus status);

    long countByPrimaryAgent_Id(UUID agentId);

    long countByPrimaryAgent_IdAndStatus(UUID agentId, PropertyStatus status);

    @Query("""
            select p.status as status, count(p) as count
            from Property p
            group by p.status
            """)
    List<PropertyStatusCountProjection> countAllGroupByStatus();

    @Query("""
            select p.status as status, count(p) as count
            from Property p
            where p.primaryAgent.id = :agentId
            group by p.status
            """)
    List<PropertyStatusCountProjection> countByAgentGroupByStatus(
            @Param("agentId") UUID agentId);
}
