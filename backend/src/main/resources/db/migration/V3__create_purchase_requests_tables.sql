CREATE SEQUENCE purchase_request_number_seq START WITH 1 INCREMENT BY 1;

CREATE TABLE purchase_requests (
    id UUID PRIMARY KEY,
    request_number VARCHAR(50) NOT NULL UNIQUE,
    requested_by UUID NOT NULL,
    assigned_manager_id UUID NOT NULL,
    vendor_id UUID NOT NULL,
    title VARCHAR(150) NOT NULL,
    reason TEXT NOT NULL,
    required_date DATE NOT NULL,
    total_estimated_amount NUMERIC(15, 2) NOT NULL DEFAULT 0.00,
    status VARCHAR(30) NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT fk_purchase_requests_employee FOREIGN KEY (requested_by) REFERENCES users(id),
    CONSTRAINT fk_purchase_requests_manager FOREIGN KEY (assigned_manager_id) REFERENCES users(id),
    CONSTRAINT fk_purchase_requests_vendor FOREIGN KEY (vendor_id) REFERENCES vendors(id),
    CONSTRAINT chk_purchase_requests_different_requester_manager CHECK (requested_by <> assigned_manager_id),
    CONSTRAINT chk_purchase_requests_amount_nonnegative CHECK (total_estimated_amount >= 0),
    CONSTRAINT chk_purchase_requests_status CHECK (status IN ('PENDING_APPROVAL', 'APPROVED', 'REJECTED', 'CANCELLED'))
);

CREATE INDEX idx_purchase_requests_requester_status
    ON purchase_requests (requested_by, status);

CREATE INDEX idx_purchase_requests_manager_status
    ON purchase_requests (assigned_manager_id, status);

CREATE TABLE purchase_request_items (
    id UUID PRIMARY KEY,
    purchase_request_id UUID NOT NULL,
    item_name VARCHAR(150) NOT NULL,
    description TEXT,
    quantity NUMERIC(12, 2) NOT NULL,
    estimated_unit_price NUMERIC(15, 2) NOT NULL,
    estimated_line_total NUMERIC(15, 2) NOT NULL,
    CONSTRAINT fk_purchase_request_items_request FOREIGN KEY (purchase_request_id)
        REFERENCES purchase_requests(id) ON DELETE CASCADE,
    CONSTRAINT chk_purchase_request_items_quantity_positive CHECK (quantity > 0),
    CONSTRAINT chk_purchase_request_items_price_nonnegative CHECK (estimated_unit_price >= 0),
    CONSTRAINT chk_purchase_request_items_total_nonnegative CHECK (estimated_line_total >= 0)
);

CREATE INDEX idx_purchase_request_items_request
    ON purchase_request_items (purchase_request_id);
