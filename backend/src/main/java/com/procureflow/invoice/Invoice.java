package com.procureflow.invoice;

import com.procureflow.purchaseorder.PurchaseOrder;
import com.procureflow.vendor.Vendor;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

@Entity
@Table(name = "invoices", uniqueConstraints =
        @UniqueConstraint(name = "uq_invoices_vendor_number", columnNames = {"vendor_id", "invoice_number"}))
public class Invoice {
    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;
    @Column(name = "invoice_number", nullable = false, length = 100, updatable = false)
    private String invoiceNumber;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "purchase_order_id", nullable = false, updatable = false)
    private PurchaseOrder purchaseOrder;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "vendor_id", nullable = false, updatable = false)
    private Vendor vendor;
    @Column(name = "invoice_date", nullable = false, updatable = false)
    private LocalDate invoiceDate;
    @Column(name = "due_date", updatable = false)
    private LocalDate dueDate;
    @Column(name = "invoice_amount", nullable = false, precision = 15, scale = 2, updatable = false)
    private BigDecimal invoiceAmount;
    @Column(name = "tax_amount", precision = 15, scale = 2, updatable = false)
    private BigDecimal taxAmount;
    @Column(name = "currency", nullable = false, length = 3, updatable = false)
    private String currency = "INR";
    @Column(name = "file_reference", nullable = false, length = 255, updatable = false)
    private String fileReference;
    @Column(name = "original_file_name", nullable = false, length = 255, updatable = false)
    private String originalFileName;
    @Column(name = "file_size_bytes", nullable = false, updatable = false)
    private long fileSizeBytes;
    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 30)
    private InvoiceStatus status = InvoiceStatus.RECEIVED;
    @Enumerated(EnumType.STRING)
    @Column(name = "payment_status", nullable = false, length = 30)
    private InvoicePaymentStatus paymentStatus = InvoicePaymentStatus.PENDING;
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected Invoice() { }

    public Invoice(UUID id, String invoiceNumber, PurchaseOrder purchaseOrder, Vendor vendor,
            LocalDate invoiceDate, LocalDate dueDate, BigDecimal invoiceAmount, BigDecimal taxAmount,
            String fileReference, String originalFileName, long fileSizeBytes) {
        this.id = id;
        this.invoiceNumber = invoiceNumber;
        this.purchaseOrder = purchaseOrder;
        this.vendor = vendor;
        this.invoiceDate = invoiceDate;
        this.dueDate = dueDate;
        this.invoiceAmount = invoiceAmount;
        this.taxAmount = taxAmount;
        this.fileReference = fileReference;
        this.originalFileName = originalFileName;
        this.fileSizeBytes = fileSizeBytes;
    }

    public void transitionTo(InvoiceStatus next) {
        boolean allowed = switch (status) {
            case RECEIVED -> next == InvoiceStatus.UNDER_REVIEW || next == InvoiceStatus.REJECTED;
            case UNDER_REVIEW -> next == InvoiceStatus.VERIFIED || next == InvoiceStatus.REJECTED;
            case VERIFIED, REJECTED -> false;
        };
        if (!allowed) throw new IllegalStateException("Invoice cannot transition from " + status + " to " + next);
        status = next;
    }

    @PrePersist void onCreate() { Instant now = Instant.now(); if (createdAt == null) createdAt = now; if (updatedAt == null) updatedAt = now; }
    @PreUpdate void onUpdate() { updatedAt = Instant.now(); }
    public UUID getId() { return id; }
    public String getInvoiceNumber() { return invoiceNumber; }
    public UUID getPurchaseOrderId() { return purchaseOrder.getId(); }
    public PurchaseOrder getPurchaseOrderForProcessing() { return purchaseOrder; }
    public UUID getVendorId() { return vendor.getId(); }
    public String getVendorName() { return vendor.getCompanyName(); }
    public LocalDate getInvoiceDate() { return invoiceDate; }
    public LocalDate getDueDate() { return dueDate; }
    public BigDecimal getInvoiceAmount() { return invoiceAmount; }
    public BigDecimal getTaxAmount() { return taxAmount; }
    public String getCurrency() { return currency; }
    public String getFileReference() { return fileReference; }
    public String getOriginalFileName() { return originalFileName; }
    public long getFileSizeBytes() { return fileSizeBytes; }
    public InvoiceStatus getStatus() { return status; }
    public InvoicePaymentStatus getPaymentStatus() { return paymentStatus; }
    public void updatePaymentStatus(InvoicePaymentStatus next) { this.paymentStatus = next; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
}
