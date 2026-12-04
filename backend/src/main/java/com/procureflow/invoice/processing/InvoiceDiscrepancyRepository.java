package com.procureflow.invoice.processing;

import jakarta.persistence.LockModeType;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface InvoiceDiscrepancyRepository extends JpaRepository<InvoiceDiscrepancy, UUID> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select d from InvoiceDiscrepancy d where d.id = :id")
    Optional<InvoiceDiscrepancy> findByIdForUpdate(@Param("id") UUID id);

    List<InvoiceDiscrepancy> findByInvoiceIdOrderByCreatedAt(UUID invoiceId);

    boolean existsByInvoiceIdAndStatus(UUID invoiceId, String status);

    void deleteByInvoiceIdAndStatus(UUID invoiceId, String status);

    long countByStatus(String status);

    long countByStatusAndCreatedAtBefore(String status, Instant cutoff);

    long countByStatusInAndResolvedAtGreaterThanEqualAndResolvedAtLessThan(
            Collection<String> statuses, Instant from, Instant to);

    @Query("select d.type, count(d) from InvoiceDiscrepancy d where d.status = 'OPEN' group by d.type")
    List<Object[]> countOpenGroupedByType();

    @Query(value = "select d.id, inv.id, inv.invoice_number, v.company_name, d.discrepancy_type, d.description, d.created_at "
            + "from invoice_discrepancies d "
            + "join invoices inv on inv.id = d.invoice_id "
            + "join vendors v on v.id = inv.vendor_id "
            + "where d.resolution_status = 'OPEN' "
            + "order by d.created_at desc, d.id desc "
            + "limit :limit", nativeQuery = true)
    List<Object[]> findRecentOpenAlerts(@Param("limit") int limit);

    @Query(value = "select count(d.id) from invoice_discrepancies d "
            + "join invoices inv on inv.id = d.invoice_id "
            + "join purchase_orders po on po.id = inv.purchase_order_id "
            + "join purchase_requests pr on pr.id = po.purchase_request_id "
            + "where d.resolution_status = 'OPEN' and pr.requested_by = :employeeId", nativeQuery = true)
    long countOpenByEmployee(@Param("employeeId") UUID employeeId);

    @Query(value = "select count(d.id) from invoice_discrepancies d "
            + "join invoices inv on inv.id = d.invoice_id "
            + "join purchase_orders po on po.id = inv.purchase_order_id "
            + "join purchase_requests pr on pr.id = po.purchase_request_id "
            + "where d.resolution_status = 'OPEN' and pr.assigned_manager_id = :managerId", nativeQuery = true)
    long countOpenByManager(@Param("managerId") UUID managerId);
}
