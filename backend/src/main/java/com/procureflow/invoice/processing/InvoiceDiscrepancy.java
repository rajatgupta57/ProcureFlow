package com.procureflow.invoice.processing;
import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;
@Entity @Table(name="invoice_discrepancies")
public class InvoiceDiscrepancy {
 @Id private UUID id; @Column(name="invoice_id",nullable=false) private UUID invoiceId;
 @Column(name="discrepancy_type",nullable=false) private String type;
 @Column(name="expected_value") private String expected; @Column(name="actual_value") private String actual;
 @Column(nullable=false) private String description;
 @Column(name="resolution_status",nullable=false) private String status="OPEN";
 @Column(name="resolution_notes") private String notes; @Column(name="resolved_by") private UUID resolvedBy;
 @Column(name="resolved_at") private Instant resolvedAt; @Column(name="created_at",nullable=false) private Instant createdAt=Instant.now();
 protected InvoiceDiscrepancy() {}
 public InvoiceDiscrepancy(UUID invoiceId,String type,String expected,String actual,String description){this.id=UUID.randomUUID();this.invoiceId=invoiceId;this.type=type;this.expected=expected;this.actual=actual;this.description=description;}
 public void resolve(String status,String notes,UUID user){if(!this.status.equals("OPEN"))throw new IllegalStateException("Discrepancy is already closed");this.status=status;this.notes=notes;this.resolvedBy=user;this.resolvedAt=Instant.now();}
 public UUID getId(){return id;} public UUID getInvoiceId(){return invoiceId;} public String getType(){return type;} public String getExpected(){return expected;} public String getActual(){return actual;} public String getDescription(){return description;} public String getStatus(){return status;} public String getNotes(){return notes;} public UUID getResolvedBy(){return resolvedBy;} public Instant getResolvedAt(){return resolvedAt;} public Instant getCreatedAt(){return createdAt;}
}
