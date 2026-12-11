package com.estatevista.audit.repository;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import com.estatevista.audit.entity.AuditLog;
import com.estatevista.dashboard.dto.RecentAuditActivity;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/**
 * Persistence access for append-only audit history.
 */
public interface AuditLogRepository extends JpaRepository<AuditLog, UUID>,
        org.springframework.data.jpa.repository.JpaSpecificationExecutor<AuditLog> {

    /**
     * Bounded platform-activity projection. Only explicit property and inquiry
     * status actions are whitelisted; security events and private chat actions
     * are excluded.
     */
    @Query("""
            select new com.estatevista.dashboard.dto.RecentAuditActivity(
                a.id, a.action, a.entityType, a.entityId, a.createdAt)
            from AuditLog a
            where a.createdAt >= :since
              and (substring(a.action, 1, 9) = 'PROPERTY_'
                   or a.action = 'INQUIRY_STATUS_CHANGED')
            order by a.createdAt desc, a.id desc
            """)
    List<RecentAuditActivity> findRecentAdminActivity(
            @Param("since") Instant since, Pageable pageable);
}
