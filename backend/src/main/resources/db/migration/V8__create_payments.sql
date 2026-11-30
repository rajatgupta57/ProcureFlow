ALTER TABLE invoices ADD COLUMN payment_status VARCHAR(30) NOT NULL DEFAULT 'PENDING';
ALTER TABLE invoices ADD CONSTRAINT chk_invoices_payment_status
    CHECK (payment_status IN ('PENDING', 'PARTIALLY_PAID', 'PAID'));

CREATE TABLE payments (
    id UUID PRIMARY KEY,
    invoice_id UUID NOT NULL REFERENCES invoices(id),
    transaction_reference VARCHAR(150) NOT NULL UNIQUE,
    payment_date DATE NOT NULL,
    amount NUMERIC(15, 2) NOT NULL,
    payment_method VARCHAR(30) NOT NULL,
    status VARCHAR(20) NOT NULL,
    notes TEXT,
    recorded_by UUID NOT NULL REFERENCES users(id),
    status_changed_by UUID REFERENCES users(id),
    status_reason TEXT,
    status_changed_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT chk_payments_amount_positive CHECK (amount > 0),
    CONSTRAINT chk_payments_method CHECK (payment_method IN ('BANK_TRANSFER', 'UPI', 'CHEQUE', 'OTHER')),
    CONSTRAINT chk_payments_status CHECK (status IN ('RECORDED', 'FAILED', 'REVERSED'))
);

CREATE INDEX idx_payments_invoice_created ON payments(invoice_id, created_at DESC);
CREATE INDEX idx_payments_status_date ON payments(status, payment_date DESC);
CREATE INDEX idx_payments_recorded_by ON payments(recorded_by);
