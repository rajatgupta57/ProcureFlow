CREATE TABLE vendor_upload_links (
    id UUID PRIMARY KEY,
    purchase_order_id UUID NOT NULL REFERENCES purchase_orders(id),
    token_hash CHAR(64) NOT NULL UNIQUE,
    status VARCHAR(20) NOT NULL,
    expires_at TIMESTAMPTZ NOT NULL,
    created_by UUID NOT NULL,
    created_at TIMESTAMPTZ NOT NULL,
    revoked_at TIMESTAMPTZ,
    CONSTRAINT chk_vendor_upload_link_status CHECK (status IN ('ACTIVE', 'REVOKED'))
);
CREATE UNIQUE INDEX uq_vendor_upload_link_active_po ON vendor_upload_links(purchase_order_id) WHERE status = 'ACTIVE';
CREATE INDEX idx_vendor_upload_link_expiry ON vendor_upload_links(expires_at) WHERE status = 'ACTIVE';
CREATE INDEX idx_vendor_upload_link_po ON vendor_upload_links(purchase_order_id, created_at DESC);
