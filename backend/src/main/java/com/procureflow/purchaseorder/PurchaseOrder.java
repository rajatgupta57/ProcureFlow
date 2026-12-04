package com.procureflow.purchaseorder;

import com.procureflow.employee.Employee;
import com.procureflow.purchaserequest.PurchaseRequest;
import com.procureflow.vendor.Vendor;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Entity
@Table(name = "purchase_orders")
public class PurchaseOrder {
    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;
    @Column(name = "po_number", nullable = false, unique = true, length = 50, updatable = false)
    private String poNumber;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "purchase_request_id", nullable = false, updatable = false)
    private PurchaseRequest purchaseRequest;
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "replaces_purchase_order_id", updatable = false)
    private PurchaseOrder replacesPurchaseOrder;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "vendor_id", nullable = false, updatable = false)
    private Vendor vendor;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "created_by", nullable = false, updatable = false)
    private Employee createdBy;
    @Column(name = "order_date", nullable = false, updatable = false)
    private LocalDate orderDate;
    @Column(name = "subtotal", nullable = false, precision = 15, scale = 2, updatable = false)
    private BigDecimal subtotal;
    @Column(name = "tax_amount", nullable = false, precision = 15, scale = 2, updatable = false)
    private BigDecimal taxAmount;
    @Column(name = "total_amount", nullable = false, precision = 15, scale = 2, updatable = false)
    private BigDecimal totalAmount;
    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 30)
    private PurchaseOrderStatus status;
    @Version
    @Column(name = "version", nullable = false)
    private long version;
    @OneToMany(mappedBy = "purchaseOrder", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<PurchaseOrderItem> items = new ArrayList<>();
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected PurchaseOrder() { }

    public PurchaseOrder(UUID id, String poNumber, PurchaseRequest purchaseRequest, Vendor vendor,
            Employee createdBy, LocalDate orderDate, List<PurchaseOrderItemData> itemData,
            BigDecimal subtotal, BigDecimal taxAmount, BigDecimal totalAmount) {
        this(id, poNumber, purchaseRequest, null, vendor, createdBy, orderDate, itemData, subtotal, taxAmount, totalAmount);
    }

    public PurchaseOrder(UUID id, String poNumber, PurchaseRequest purchaseRequest,
            PurchaseOrder replacesPurchaseOrder, Vendor vendor,
            Employee createdBy, LocalDate orderDate, List<PurchaseOrderItemData> itemData,
            BigDecimal subtotal, BigDecimal taxAmount, BigDecimal totalAmount) {
        this.id = id;
        this.poNumber = poNumber;
        this.purchaseRequest = purchaseRequest;
        this.replacesPurchaseOrder = replacesPurchaseOrder;
        this.vendor = vendor;
        this.createdBy = createdBy;
        this.orderDate = orderDate;
        this.status = PurchaseOrderStatus.CREATED;
        this.subtotal = subtotal;
        this.taxAmount = taxAmount;
        this.totalAmount = totalAmount;
        itemData.forEach(item -> this.items.add(new PurchaseOrderItem(this, item.itemName(),
                item.description(), item.quantity(), item.unitPrice(), item.taxRate(),
                item.taxAmount(), item.lineTotal())));
    }

    public void transitionTo(PurchaseOrderStatus nextStatus) {
        boolean allowed = switch (status) {
            case CREATED -> nextStatus == PurchaseOrderStatus.SENT || nextStatus == PurchaseOrderStatus.CANCELLED;
            case SENT -> nextStatus == PurchaseOrderStatus.PARTIALLY_BILLED
                    || nextStatus == PurchaseOrderStatus.COMPLETED || nextStatus == PurchaseOrderStatus.CANCELLED;
            case PARTIALLY_BILLED -> nextStatus == PurchaseOrderStatus.COMPLETED
                    || nextStatus == PurchaseOrderStatus.CANCELLED;
            case COMPLETED, CANCELLED -> false;
        };
        if (!allowed) throw new IllegalStateException("Purchase order cannot transition from "
                + status + " to " + nextStatus);
        this.status = nextStatus;
    }

    public void applyLifecycleStatus(PurchaseOrderStatus nextStatus) {
        if (this.status == PurchaseOrderStatus.CREATED || this.status == PurchaseOrderStatus.CANCELLED) {
            throw new IllegalStateException("Cannot recalculate lifecycle status from " + this.status);
        }
        if (nextStatus != PurchaseOrderStatus.SENT
                && nextStatus != PurchaseOrderStatus.PARTIALLY_BILLED
                && nextStatus != PurchaseOrderStatus.COMPLETED) {
            throw new IllegalStateException("Invalid lifecycle target status: " + nextStatus);
        }
        this.status = nextStatus;
    }

    @PrePersist
    void onCreate() {
        Instant now = Instant.now();
        if (createdAt == null) createdAt = now;
        if (updatedAt == null) updatedAt = now;
    }

    @PreUpdate
    void onUpdate() { updatedAt = Instant.now(); }

    public UUID getId() { return id; }
    public String getPoNumber() { return poNumber; }
    public UUID getPurchaseRequestId() { return purchaseRequest.getId(); }
    public String getRequestNumber() { return purchaseRequest.getRequestNumber(); }
    public UUID getReplacesPurchaseOrderId() {
        return replacesPurchaseOrder == null ? null : replacesPurchaseOrder.getId();
    }
    public String getReplacesPoNumber() {
        return replacesPurchaseOrder == null ? null : replacesPurchaseOrder.getPoNumber();
    }
    public UUID getVendorId() { return vendor.getId(); }
    public Vendor getVendor() { return vendor; }
    public String getVendorName() { return vendor.getCompanyName(); }
    public UUID getCreatedById() { return createdBy.getId(); }
    public LocalDate getOrderDate() { return orderDate; }
    public BigDecimal getSubtotal() { return subtotal; }
    public BigDecimal getTaxAmount() { return taxAmount; }
    public BigDecimal getTotalAmount() { return totalAmount; }
    public PurchaseOrderStatus getStatus() { return status; }
    public long getVersion() { return version; }
    public List<PurchaseOrderItem> getItems() { return List.copyOf(items); }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }

    public record PurchaseOrderItemData(String itemName, String description, BigDecimal quantity,
            BigDecimal unitPrice, BigDecimal taxRate, BigDecimal taxAmount, BigDecimal lineTotal) { }
}
