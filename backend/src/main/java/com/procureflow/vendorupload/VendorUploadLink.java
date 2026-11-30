package com.procureflow.vendorupload;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "vendor_upload_links")
public class VendorUploadLink {
    @Id private UUID id;
    @Column(name = "purchase_order_id", nullable = false, updatable = false) private UUID purchaseOrderId;
    @Column(name = "token_hash", nullable = false, unique = true, updatable = false, length = 64) private String tokenHash;
    @Column(nullable = false, length = 20) private String status;
    @Column(name = "expires_at", nullable = false) private Instant expiresAt;
    @Column(name = "created_by", nullable = false, updatable = false) private UUID createdBy;
    @Column(name = "created_at", nullable = false, updatable = false) private Instant createdAt;
    @Column(name = "revoked_at") private Instant revokedAt;

    protected VendorUploadLink() { }
    public VendorUploadLink(UUID id, UUID purchaseOrderId, String tokenHash, UUID createdBy, Instant now, Instant expiresAt) {
        this.id = id; this.purchaseOrderId = purchaseOrderId; this.tokenHash = tokenHash;
        this.createdBy = createdBy; this.createdAt = now; this.expiresAt = expiresAt; this.status = "ACTIVE";
    }
    public void revoke(Instant now) { if ("ACTIVE".equals(status)) { status = "REVOKED"; revokedAt = now; } }
    public UUID getId() { return id; }
    public UUID getPurchaseOrderId() { return purchaseOrderId; }
    public String getTokenHash() { return tokenHash; }
    public String getStatus() { return status; }
    public Instant getExpiresAt() { return expiresAt; }
    public UUID getCreatedBy() { return createdBy; }
    public Instant getCreatedAt() { return createdAt; }
}
