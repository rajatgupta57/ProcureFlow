CREATE TABLE invoice_extractions (
    id UUID PRIMARY KEY,
    invoice_id UUID NOT NULL UNIQUE REFERENCES invoices(id) ON DELETE CASCADE,
    status VARCHAR(30) NOT NULL,
    extracted_invoice_number VARCHAR(100), invoice_date DATE, due_date DATE,
    vendor_name VARCHAR(255), vendor_gstin VARCHAR(15), po_number VARCHAR(50),
    currency VARCHAR(3), subtotal NUMERIC(15,2), tax_amount NUMERIC(15,2), total_amount NUMERIC(15,2),
    error_message TEXT, attempts INTEGER NOT NULL DEFAULT 0,
    extracted_json TEXT,
    started_at TIMESTAMPTZ, completed_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(), updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT chk_invoice_extractions_status CHECK (status IN ('PENDING_EXTRACTION','PROCESSING','EXTRACTION_FAILED','EXTRACTED','MATCHED','DISCREPANCY_FOUND','RESOLVED'))
);
CREATE TABLE invoice_extracted_items (
    id UUID PRIMARY KEY, extraction_id UUID NOT NULL REFERENCES invoice_extractions(id) ON DELETE CASCADE,
    description TEXT, quantity NUMERIC(12,2), unit_price NUMERIC(15,2), tax_rate NUMERIC(5,2), line_total NUMERIC(15,2)
);
CREATE INDEX idx_invoice_extractions_status ON invoice_extractions(status, updated_at);
CREATE INDEX idx_invoice_extracted_items_extraction ON invoice_extracted_items(extraction_id);
CREATE TABLE invoice_discrepancies (
    id UUID PRIMARY KEY, invoice_id UUID NOT NULL REFERENCES invoices(id) ON DELETE CASCADE,
    discrepancy_type VARCHAR(40) NOT NULL, expected_value TEXT, actual_value TEXT,
    description TEXT NOT NULL, resolution_status VARCHAR(20) NOT NULL DEFAULT 'OPEN',
    resolution_notes TEXT, resolved_by UUID REFERENCES users(id), resolved_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT chk_discrepancy_status CHECK (resolution_status IN ('OPEN','RESOLVED','DISMISSED'))
);
CREATE INDEX idx_invoice_discrepancies_invoice ON invoice_discrepancies(invoice_id, created_at);
CREATE INDEX idx_invoice_discrepancies_status ON invoice_discrepancies(resolution_status);
