package com.procureflow.audit;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface AuditEventRepository extends JpaRepository<AuditEvent, UUID>, JpaSpecificationExecutor<AuditEvent> {
    @Query("select ae from AuditEvent ae where ae.entityType = 'PURCHASE_REQUEST' and ae.entityId in (select pr.id from PurchaseRequest pr where pr.requestedBy.id = :employeeId) and ae.occurredAt >= :from and ae.occurredAt < :to order by ae.occurredAt desc, ae.id desc")
    List<AuditEvent> findRecentEmployeePurchaseRequestActivity(@Param("employeeId") UUID employeeId,
            @Param("from") Instant from, @Param("to") Instant to, Pageable pageable);

    @Query("select count(ae) from AuditEvent ae where ae.occurredAt >= :from and ae.occurredAt < :to")
    long countEventsInRange(@Param("from") Instant from, @Param("to") Instant to);

    @Query("select ae.action, count(ae) from AuditEvent ae where ae.occurredAt >= :from and ae.occurredAt < :to group by ae.action")
    List<Object[]> countGroupedByAction(@Param("from") Instant from, @Param("to") Instant to);

    @Query("select ae.entityType, count(ae) from AuditEvent ae where ae.occurredAt >= :from and ae.occurredAt < :to group by ae.entityType")
    List<Object[]> countGroupedByEntityType(@Param("from") Instant from, @Param("to") Instant to);

    @Query("select ae from AuditEvent ae where ae.occurredAt >= :from and ae.occurredAt < :to order by ae.occurredAt desc, ae.id desc")
    List<AuditEvent> findRecentEvents(@Param("from") Instant from, @Param("to") Instant to, Pageable pageable);

    Page<AuditEvent> findByEntityTypeAndEntityIdOrderByOccurredAtDescIdDesc(
            String entityType, UUID entityId, Pageable pageable);
}
