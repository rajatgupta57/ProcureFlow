package com.procureflow.invoice.processing;
import jakarta.persistence.LockModeType;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
public interface InvoiceExtractionRepository extends JpaRepository<InvoiceExtraction, UUID> {
    @Lock(LockModeType.PESSIMISTIC_WRITE) Optional<InvoiceExtraction> findByInvoiceId(UUID invoiceId);
    @Query(value="select sum(e.total_amount) from invoice_extractions e join invoices i on i.id=e.invoice_id where i.purchase_order_id=:poId and e.status in ('MATCHED','DISCREPANCY_FOUND','RESOLVED')",nativeQuery=true)
    java.math.BigDecimal sumExtractedTotalsForPo(@Param("poId") UUID poId);
}
