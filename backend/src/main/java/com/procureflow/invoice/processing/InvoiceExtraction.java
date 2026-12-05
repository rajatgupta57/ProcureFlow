package com.procureflow.invoice.processing;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;

@Entity @Table(name="invoice_extractions")
public class InvoiceExtraction {
    @Id private UUID id;
    @Column(name="invoice_id", nullable=false, unique=true) private UUID invoiceId;
    @Enumerated(EnumType.STRING) @Column(nullable=false) private ExtractionStatus status;
    @Column(name="extracted_json", columnDefinition="text") private String extractedJson;
    @Column(name="total_amount", precision=15, scale=2) private java.math.BigDecimal extractedTotal;
    @Column(name="error_message", columnDefinition="text") private String errorMessage;
    @Column(nullable=false) private int attempts;
    @Column(name="started_at") private Instant startedAt;
    @Column(name="completed_at") private Instant completedAt;
    @Column(name="created_at", nullable=false, updatable=false) private Instant createdAt;
    @Column(name="updated_at", nullable=false) private Instant updatedAt;
    @Version @Column(nullable=false) private long version;
    protected InvoiceExtraction() {}
    public InvoiceExtraction(UUID invoiceId) { Instant now = Instant.now(); this.id=UUID.randomUUID(); this.invoiceId=invoiceId; this.status=ExtractionStatus.PENDING_EXTRACTION; this.createdAt=now; this.updatedAt=now; }
    @PrePersist void onCreate() { Instant now = Instant.now(); if (createdAt == null) createdAt = now; if (updatedAt == null) updatedAt = now; }
    @PreUpdate void onUpdate() { updatedAt = Instant.now(); }
    public void start() { if(status==ExtractionStatus.PROCESSING) throw new IllegalStateException("Invoice extraction is already processing"); status=ExtractionStatus.PROCESSING; startedAt=Instant.now(); updatedAt=startedAt; errorMessage=null; attempts++; }
    public void resetStaleProcessing() { if (status == ExtractionStatus.PROCESSING) { status = ExtractionStatus.EXTRACTION_FAILED; errorMessage = "Previous extraction timed out; retrying"; updatedAt = Instant.now(); } }
    public void complete(String json, java.math.BigDecimal total, boolean discrepancy) { extractedJson=json; extractedTotal=total; errorMessage=null; status=discrepancy?ExtractionStatus.DISCREPANCY_FOUND:ExtractionStatus.MATCHED; completedAt=Instant.now(); updatedAt=completedAt; }
    public void fail(String message) { status=ExtractionStatus.EXTRACTION_FAILED; errorMessage=message; completedAt=Instant.now(); updatedAt=completedAt; }
    public void markResolved() { if (status == ExtractionStatus.DISCREPANCY_FOUND) { status = ExtractionStatus.RESOLVED; updatedAt = Instant.now(); } }
    public UUID getId(){return id;} public UUID getInvoiceId(){return invoiceId;} public ExtractionStatus getStatus(){return status;}
    public String getExtractedJson(){return extractedJson;} public String getErrorMessage(){return errorMessage;}
    public int getAttempts(){return attempts;} public Instant getStartedAt(){return startedAt;} public Instant getCompletedAt(){return completedAt;}
    public Instant getCreatedAt(){return createdAt;} public Instant getUpdatedAt(){return updatedAt;}
}
