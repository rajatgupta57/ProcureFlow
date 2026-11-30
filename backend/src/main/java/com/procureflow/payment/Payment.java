package com.procureflow.payment;

import com.procureflow.employee.Employee;
import com.procureflow.invoice.Invoice;
import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

@Entity
@Table(name = "payments")
public class Payment {
    @Id @Column(nullable = false, updatable = false) private UUID id;
    @ManyToOne(fetch = FetchType.LAZY, optional = false) @JoinColumn(name = "invoice_id", nullable = false, updatable = false) private Invoice invoice;
    @Column(name = "transaction_reference", nullable = false, unique = true, length = 150, updatable = false) private String transactionReference;
    @Column(name = "payment_date", nullable = false, updatable = false) private LocalDate paymentDate;
    @Column(nullable = false, precision = 15, scale = 2, updatable = false) private BigDecimal amount;
    @Enumerated(EnumType.STRING) @Column(name = "payment_method", nullable = false, length = 30, updatable = false) private PaymentMethod paymentMethod;
    @Enumerated(EnumType.STRING) @Column(nullable = false, length = 20) private PaymentStatus status = PaymentStatus.RECORDED;
    @Column(columnDefinition = "text") private String notes;
    @ManyToOne(fetch = FetchType.LAZY, optional = false) @JoinColumn(name = "recorded_by", nullable = false, updatable = false) private Employee recordedBy;
    @ManyToOne(fetch = FetchType.LAZY) @JoinColumn(name = "status_changed_by") private Employee statusChangedBy;
    @Column(name = "status_reason", columnDefinition = "text") private String statusReason;
    @Column(name = "status_changed_at") private Instant statusChangedAt;
    @Column(name = "created_at", nullable = false, updatable = false) private Instant createdAt;
    @Column(name = "updated_at", nullable = false) private Instant updatedAt;

    protected Payment() { }
    public Payment(UUID id, Invoice invoice, String reference, LocalDate date, BigDecimal amount,
            PaymentMethod method, String notes, Employee recorder) {
        this.id=id; this.invoice=invoice; this.transactionReference=reference; this.paymentDate=date;
        this.amount=amount; this.paymentMethod=method; this.notes=notes; this.recordedBy=recorder;
    }
    public void changeStatus(PaymentStatus next, String reason, Employee actor) {
        if (status != PaymentStatus.RECORDED || (next != PaymentStatus.FAILED && next != PaymentStatus.REVERSED))
            throw new IllegalStateException("Only RECORDED payments can be changed to FAILED or REVERSED");
        status=next; statusReason=reason; statusChangedBy=actor; statusChangedAt=Instant.now();
    }
    @PrePersist void onCreate(){Instant now=Instant.now();if(createdAt==null)createdAt=now;if(updatedAt==null)updatedAt=now;}
    @PreUpdate void onUpdate(){updatedAt=Instant.now();}
    public UUID getId(){return id;} public UUID getInvoiceId(){return invoice.getId();}
    public UUID getVendorId(){return invoice.getVendorId();} public String getTransactionReference(){return transactionReference;}
    public LocalDate getPaymentDate(){return paymentDate;} public BigDecimal getAmount(){return amount;}
    public PaymentMethod getPaymentMethod(){return paymentMethod;} public PaymentStatus getStatus(){return status;}
    public String getNotes(){return notes;} public UUID getRecordedById(){return recordedBy.getId();}
    public UUID getStatusChangedById(){return statusChangedBy==null?null:statusChangedBy.getId();}
    public String getStatusReason(){return statusReason;} public Instant getStatusChangedAt(){return statusChangedAt;}
    public Instant getCreatedAt(){return createdAt;} public Instant getUpdatedAt(){return updatedAt;}
}
