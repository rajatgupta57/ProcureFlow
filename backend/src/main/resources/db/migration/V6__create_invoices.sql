CREATE TABLE invoices (
    id UUID PRIMARY KEY,
    invoice_number VARCHAR(100) NOT NULL,
    purchase_order_id UUID NOT NULL,
    vendor_id UUID NOT NULL,
    invoice_date DATE NOT NULL,
    due_date DATE,
    invoice_amount NUMERIC(15, 2) NOT NULL,
    tax_amount NUMERIC(15, 2),
    currency VARCHAR(3) NOT NULL DEFAULT 'INR',
    file_reference VARCHAR(255) NOT NULL,
    original_file_name VARCHAR(255) NOT NULL,
    file_size_bytes BIGINT NOT NULL,
    status VARCHAR(30) NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT fk_invoices_po_vendor FOREIGN KEY (purchase_order_id, vendor_id)
        REFERENCES purchase_orders(id, vendor_id),
    CONSTRAINT uq_invoices_vendor_number UNIQUE (vendor_id, invoice_number),
    CONSTRAINT chk_invoices_amount_positive CHECK (invoice_amount > 0),
    CONSTRAINT chk_invoices_tax_nonnegative CHECK (tax_amount IS NULL OR tax_amount >= 0),
    CONSTRAINT chk_invoices_currency CHECK (currency = 'INR'),
    CONSTRAINT chk_invoices_file_size CHECK (file_size_bytes > 0 AND file_size_bytes <= 10485760),
    CONSTRAINT chk_invoices_status CHECK (status IN ('RECEIVED', 'UNDER_REVIEW', 'VERIFIED', 'REJECTED'))
);

CREATE INDEX idx_invoices_po_created ON invoices (purchase_order_id, created_at DESC);
CREATE INDEX idx_invoices_vendor_created ON invoices (vendor_id, created_at DESC);
CREATE INDEX idx_invoices_status_created ON invoices (status, created_at DESC);
