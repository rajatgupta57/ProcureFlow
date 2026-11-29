package com.procureflow.purchaserequest;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.UUID;

@Entity
@Table(name = "purchase_request_items")
public class PurchaseRequestItem {
    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "purchase_request_id", nullable = false)
    private PurchaseRequest purchaseRequest;

    @Column(name = "item_name", nullable = false, length = 150)
    private String itemName;

    @Column(name = "description", columnDefinition = "text")
    private String description;

    @Column(name = "quantity", nullable = false, precision = 12, scale = 2)
    private BigDecimal quantity;

    @Column(name = "estimated_unit_price", nullable = false, precision = 15, scale = 2)
    private BigDecimal estimatedUnitPrice;

    @Column(name = "estimated_line_total", nullable = false, precision = 15, scale = 2)
    private BigDecimal estimatedLineTotal;

    protected PurchaseRequestItem() { }

    PurchaseRequestItem(PurchaseRequest purchaseRequest, String itemName, String description,
                        BigDecimal quantity, BigDecimal estimatedUnitPrice) {
        this.id = UUID.randomUUID();
        this.purchaseRequest = purchaseRequest;
        this.itemName = itemName.trim();
        this.description = clean(description);
        this.quantity = quantity.setScale(2, RoundingMode.UNNECESSARY);
        this.estimatedUnitPrice = estimatedUnitPrice.setScale(2, RoundingMode.UNNECESSARY);
        this.estimatedLineTotal = quantity.multiply(estimatedUnitPrice).setScale(2, RoundingMode.HALF_UP);
    }

    private String clean(String value) { return value == null || value.isBlank() ? null : value.trim(); }

    public UUID getId() { return id; }
    public String getItemName() { return itemName; }
    public String getDescription() { return description; }
    public BigDecimal getQuantity() { return quantity; }
    public BigDecimal getEstimatedUnitPrice() { return estimatedUnitPrice; }
    public BigDecimal getEstimatedLineTotal() { return estimatedLineTotal; }
}
