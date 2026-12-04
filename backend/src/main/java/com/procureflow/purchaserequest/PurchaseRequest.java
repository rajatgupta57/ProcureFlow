package com.procureflow.purchaserequest;

import com.procureflow.employee.Employee;
import com.procureflow.vendor.Vendor;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Entity
@Table(name = "purchase_requests")
public class PurchaseRequest {
    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "request_number", nullable = false, unique = true, length = 50)
    private String requestNumber;

    @ManyToOne(fetch = jakarta.persistence.FetchType.LAZY, optional = false)
    @JoinColumn(name = "requested_by", nullable = false)
    private Employee requestedBy;

    @ManyToOne(fetch = jakarta.persistence.FetchType.LAZY, optional = false)
    @JoinColumn(name = "assigned_manager_id", nullable = false)
    private Employee assignedManager;

    @ManyToOne(fetch = jakarta.persistence.FetchType.LAZY, optional = false)
    @JoinColumn(name = "vendor_id", nullable = false)
    private Vendor vendor;

    @Column(name = "title", nullable = false, length = 150)
    private String title;

    @Column(name = "reason", nullable = false, columnDefinition = "text")
    private String description;

    @Column(name = "required_date", nullable = false)
    private LocalDate requiredDate;

    @Column(name = "total_estimated_amount", nullable = false, precision = 15, scale = 2)
    private BigDecimal estimatedAmount;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 30)
    private PurchaseRequestStatus status;

    @OneToMany(mappedBy = "purchaseRequest", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<PurchaseRequestItem> items = new ArrayList<>();

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected PurchaseRequest() { }

    public PurchaseRequest(UUID id, String requestNumber, Employee requestedBy, Employee assignedManager,
                           Vendor vendor, String title, String description, LocalDate requiredDate,
                           List<PurchaseRequestItemData> itemData) {
        this.id = id;
        this.requestNumber = requestNumber;
        this.requestedBy = requestedBy;
        this.assignedManager = assignedManager;
        this.vendor = vendor;
        this.status = PurchaseRequestStatus.PENDING_APPROVAL;
        updateDetails(title, description, requiredDate, itemData);
    }

    public void updateDetails(String title, String description, LocalDate requiredDate,
                              List<PurchaseRequestItemData> itemData) {
        this.title = title.trim();
        this.description = description.trim();
        this.requiredDate = requiredDate;
        this.items.clear();
        itemData.forEach(item -> this.items.add(new PurchaseRequestItem(this, item.itemName(),
                item.description(), item.quantity(), item.estimatedUnitPrice())));
        this.estimatedAmount = this.items.stream().map(PurchaseRequestItem::getEstimatedLineTotal)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    public void updateVendor(Vendor vendor) { this.vendor = vendor; }

    public void cancel() { this.status = PurchaseRequestStatus.CANCELLED; }

    public void approve() { this.status = PurchaseRequestStatus.APPROVED; }

    public void reject() { this.status = PurchaseRequestStatus.REJECTED; }

    @PrePersist
    void onCreate() {
        Instant now = Instant.now();
        if (createdAt == null) createdAt = now;
        if (updatedAt == null) updatedAt = now;
    }

    @PreUpdate
    void onUpdate() { updatedAt = Instant.now(); }

    public UUID getId() { return id; }
    public String getRequestNumber() { return requestNumber; }
    public UUID getRequestedById() { return requestedBy.getId(); }
    public String getRequestedByName() { return requestedBy.getFullName(); }
    public UUID getAssignedManagerId() { return assignedManager.getId(); }
    public String getAssignedManagerName() { return assignedManager.getFullName(); }
    public UUID getVendorId() { return vendor.getId(); }
    public String getVendorName() { return vendor.getCompanyName(); }
    public String getTitle() { return title; }
    public String getDescription() { return description; }
    public LocalDate getRequiredDate() { return requiredDate; }
    public BigDecimal getEstimatedAmount() { return estimatedAmount; }
    public PurchaseRequestStatus getStatus() { return status; }
    public List<PurchaseRequestItem> getItems() { return List.copyOf(items); }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }

    public record PurchaseRequestItemData(String itemName, String description, BigDecimal quantity,
                                          BigDecimal estimatedUnitPrice) { }
}
