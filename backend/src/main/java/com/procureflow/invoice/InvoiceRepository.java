package com.procureflow.invoice;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.data.jpa.repository.Lock;
import jakarta.persistence.LockModeType;

public interface InvoiceRepository extends JpaRepository<Invoice, UUID> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select i from Invoice i where i.id = :id")
    java.util.Optional<Invoice> findByIdForUpdate(@Param("id") UUID id);

    @Query("select i.purchaseOrder.id from Invoice i where i.id = :id")
    java.util.Optional<UUID> findPurchaseOrderIdById(@Param("id") UUID id);

    @Query("select coalesce(sum(i.invoiceAmount), 0) from Invoice i where i.purchaseOrder.id = :poId and i.status = com.procureflow.invoice.InvoiceStatus.VERIFIED")
    BigDecimal sumVerifiedInvoiceAmountsForPo(@Param("poId") UUID poId);

    @Query("select count(i) from Invoice i where i.purchaseOrder.id = :poId and i.status = com.procureflow.invoice.InvoiceStatus.VERIFIED")
    long countVerifiedInvoicesForPo(@Param("poId") UUID poId);
    @Query("select sum(i.invoiceAmount) from Invoice i where i.purchaseOrder.id = :poId")
    java.math.BigDecimal sumInvoiceAmountsForPo(@Param("poId") UUID poId);
    boolean existsByVendor_IdAndInvoiceNumber(UUID vendorId, String invoiceNumber);
    List<Invoice> findAllByPurchaseOrder_IdOrderByCreatedAtDesc(UUID purchaseOrderId);
    @EntityGraph(attributePaths = {"vendor", "purchaseOrder"})
    @Query("select i from Invoice i where (:poId is null or i.purchaseOrder.id = :poId) "
            + "and (:vendorId is null or i.vendor.id = :vendorId) "
            + "and (:status is null or i.status = :status)")
    Page<Invoice> search(@Param("poId") UUID poId, @Param("vendorId") UUID vendorId,
            @Param("status") InvoiceStatus status, Pageable pageable);

    @Query("select i.status, count(i) from Invoice i where i.createdAt >= :from and i.createdAt < :to group by i.status")
    List<Object[]> countGroupedByStatus(@Param("from") Instant from, @Param("to") Instant to);

    @Query("select i.paymentStatus, count(i) from Invoice i where i.createdAt >= :from and i.createdAt < :to group by i.paymentStatus")
    List<Object[]> countGroupedByPaymentStatus(@Param("from") Instant from, @Param("to") Instant to);

    @Query("select coalesce(sum(i.invoiceAmount), 0) from Invoice i where i.status = com.procureflow.invoice.InvoiceStatus.VERIFIED and i.createdAt >= :from and i.createdAt < :to")
    BigDecimal sumVerifiedAmount(@Param("from") Instant from, @Param("to") Instant to);

    @Query("select count(i) from Invoice i where i.status = com.procureflow.invoice.InvoiceStatus.VERIFIED and i.paymentStatus <> com.procureflow.invoice.InvoicePaymentStatus.PAID and i.createdAt >= :from and i.createdAt < :to")
    long countVerifiedPendingPayment(@Param("from") Instant from, @Param("to") Instant to);

    @Query("select i from Invoice i join fetch i.vendor where i.status = com.procureflow.invoice.InvoiceStatus.VERIFIED and i.paymentStatus <> com.procureflow.invoice.InvoicePaymentStatus.PAID and i.createdAt >= :from and i.createdAt < :to order by i.createdAt desc, i.id desc")
    List<Invoice> findRecentPendingPaymentInvoices(@Param("from") Instant from, @Param("to") Instant to, Pageable pageable);

    @Query(value = "select to_char(date_trunc('month', i.invoice_date), 'YYYY-MM') as ym, "
            + "coalesce(sum(i.invoice_amount), 0) "
            + "from invoices i "
            + "where i.status = 'VERIFIED' "
            + "and i.invoice_date >= :fromDate and i.invoice_date <= :toDate "
            + "group by ym order by ym asc", nativeQuery = true)
    List<Object[]> sumMonthlyVerifiedInvoicedAmount(
            @Param("fromDate") java.time.LocalDate fromDate,
            @Param("toDate") java.time.LocalDate toDate);
}
