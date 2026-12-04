package com.procureflow.invoice.processing;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.util.UUID;

@Entity
@Table(name = "invoice_extracted_items")
public class InvoiceExtractedItem {
    @Id
    private UUID id;

    @Column(name = "extraction_id", nullable = false)
    private UUID extractionId;

    @Column(name = "purchase_order_item_id")
    private UUID purchaseOrderItemId;

    @Column(columnDefinition = "text")
    private String description;

    @Column(precision = 12, scale = 2)
    private BigDecimal quantity;

    @Column(name = "unit_price", precision = 15, scale = 2)
    private BigDecimal unitPrice;

    @Column(name = "tax_rate", precision = 5, scale = 2)
    private BigDecimal taxRate;

    @Column(name = "line_total", precision = 15, scale = 2)
    private BigDecimal lineTotal;

    protected InvoiceExtractedItem() { }

    public InvoiceExtractedItem(UUID extractionId, UUID purchaseOrderItemId, String description,
            BigDecimal quantity, BigDecimal unitPrice, BigDecimal taxRate, BigDecimal lineTotal) {
        this.id = UUID.randomUUID();
        this.extractionId = extractionId;
        this.purchaseOrderItemId = purchaseOrderItemId;
        this.description = description;
        this.quantity = quantity;
        this.unitPrice = unitPrice;
        this.taxRate = taxRate;
        this.lineTotal = lineTotal;
    }

    public UUID getId() { return id; }
    public UUID getExtractionId() { return extractionId; }
    public UUID getPurchaseOrderItemId() { return purchaseOrderItemId; }
    public String getDescription() { return description; }
    public BigDecimal getQuantity() { return quantity; }
    public BigDecimal getUnitPrice() { return unitPrice; }
    public BigDecimal getTaxRate() { return taxRate; }
    public BigDecimal getLineTotal() { return lineTotal; }
}
