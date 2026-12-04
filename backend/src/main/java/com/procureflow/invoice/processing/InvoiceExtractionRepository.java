package com.procureflow.invoice.processing;
import jakarta.persistence.LockModeType;
import java.math.BigDecimal;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface InvoiceExtractionRepository extends JpaRepository<InvoiceExtraction, UUID> {
    Optional<InvoiceExtraction> findByInvoiceId(UUID invoiceId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select e from InvoiceExtraction e where e.invoiceId = :invoiceId")
    Optional<InvoiceExtraction> findByInvoiceIdForUpdate(@Param("invoiceId") UUID invoiceId);

    @Query(value = "select coalesce(sum(e.total_amount), 0) from invoice_extractions e "
            + "join invoices i on i.id = e.invoice_id "
            + "where i.purchase_order_id = :poId "
            + "and i.id <> :excludedInvoiceId "
            + "and i.status <> 'REJECTED' "
            + "and e.status in ('MATCHED', 'DISCREPANCY_FOUND', 'RESOLVED')", nativeQuery = true)
    BigDecimal sumExtractedTotalsForPo(@Param("poId") UUID poId,
            @Param("excludedInvoiceId") UUID excludedInvoiceId);

    @Query(value = "select coalesce(sum(coalesce(i.tax_amount, 0)), 0) from invoice_extractions e "
            + "join invoices i on i.id = e.invoice_id "
            + "where i.purchase_order_id = :poId "
            + "and i.id <> :excludedInvoiceId "
            + "and i.status <> 'REJECTED' "
            + "and e.status in ('MATCHED', 'DISCREPANCY_FOUND', 'RESOLVED')", nativeQuery = true)
    BigDecimal sumExtractedTaxesForPo(@Param("poId") UUID poId,
            @Param("excludedInvoiceId") UUID excludedInvoiceId);
}
