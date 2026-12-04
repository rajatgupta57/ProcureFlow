package com.procureflow.invoice.processing;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface InvoiceExtractedItemRepository extends JpaRepository<InvoiceExtractedItem, UUID> {
    List<InvoiceExtractedItem> findByExtractionId(UUID extractionId);

    void deleteByExtractionId(UUID extractionId);

    @Query(value = "select coalesce(sum(item.quantity), 0) from invoice_extracted_items item "
            + "join invoice_extractions ext on ext.id = item.extraction_id "
            + "join invoices inv on inv.id = ext.invoice_id "
            + "where item.purchase_order_item_id = :poItemId "
            + "and inv.id <> :excludedInvoiceId "
            + "and inv.status <> 'REJECTED' "
            + "and ext.status in ('MATCHED', 'DISCREPANCY_FOUND', 'RESOLVED')", nativeQuery = true)
    BigDecimal sumBilledQuantityForPoItem(@Param("poItemId") UUID poItemId,
            @Param("excludedInvoiceId") UUID excludedInvoiceId);

    @Query(value = "select item.purchase_order_item_id, coalesce(sum(item.quantity), 0) "
            + "from invoice_extracted_items item "
            + "join invoice_extractions ext on ext.id = item.extraction_id "
            + "join invoices inv on inv.id = ext.invoice_id "
            + "where inv.purchase_order_id = :poId "
            + "and inv.status = 'VERIFIED' "
            + "and ext.status in ('MATCHED', 'RESOLVED') "
            + "and item.purchase_order_item_id is not null "
            + "group by item.purchase_order_item_id", nativeQuery = true)
    List<Object[]> sumVerifiedBilledQuantitiesByPoItem(@Param("poId") UUID poId);
}
