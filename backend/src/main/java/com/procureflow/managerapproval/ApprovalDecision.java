package com.procureflow.managerapproval;

import com.procureflow.employee.Employee;
import com.procureflow.purchaserequest.PurchaseRequest;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "manager_approval_decisions")
public class ApprovalDecision {
    @Id
    @Column(nullable = false, updatable = false)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "purchase_request_id", nullable = false, unique = true, updatable = false)
    private PurchaseRequest purchaseRequest;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "manager_id", nullable = false, updatable = false)
    private Employee manager;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20, updatable = false)
    private ApprovalDecisionType decision;

    @Column(columnDefinition = "text", updatable = false)
    private String reason;

    @Column(name = "decided_at", nullable = false, updatable = false)
    private Instant decidedAt;

    protected ApprovalDecision() { }

    public ApprovalDecision(UUID id, PurchaseRequest request, Employee manager,
            ApprovalDecisionType decision, String reason) {
        this.id = id;
        this.purchaseRequest = request;
        this.manager = manager;
        this.decision = decision;
        this.reason = reason;
    }

    @PrePersist
    void onCreate() { if (decidedAt == null) decidedAt = Instant.now(); }

    public UUID getId() { return id; }
    public UUID getPurchaseRequestId() { return purchaseRequest.getId(); }
    public String getRequestNumber() { return purchaseRequest.getRequestNumber(); }
    public UUID getManagerId() { return manager.getId(); }
    public ApprovalDecisionType getDecision() { return decision; }
    public String getReason() { return reason; }
    public Instant getDecidedAt() { return decidedAt; }
}
