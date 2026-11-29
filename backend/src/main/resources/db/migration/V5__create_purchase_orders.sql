CREATE SEQUENCE purchase_order_number_seq START WITH 1 INCREMENT BY 1;

CREATE TABLE purchase_orders (
    id UUID PRIMARY KEY,
    po_number VARCHAR(50) NOT NULL UNIQUE,
    purchase_request_id UUID NOT NULL UNIQUE,
    vendor_id UUID NOT NULL,
    created_by UUID NOT NULL,
    order_date DATE NOT NULL,
    subtotal NUMERIC(15, 2) NOT NULL,
    tax_amount NUMERIC(15, 2) NOT NULL DEFAULT 0.00,
    total_amount NUMERIC(15, 2) NOT NULL,
    status VARCHAR(30) NOT NULL,
    version BIGINT NOT NULL DEFAULT 0,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT fk_purchase_orders_request FOREIGN KEY (purchase_request_id)
        REFERENCES purchase_requests(id),
    CONSTRAINT fk_purchase_orders_vendor FOREIGN KEY (vendor_id) REFERENCES vendors(id),
    CONSTRAINT fk_purchase_orders_creator FOREIGN KEY (created_by) REFERENCES users(id),
    CONSTRAINT chk_purchase_orders_subtotal_nonnegative CHECK (subtotal >= 0),
    CONSTRAINT chk_purchase_orders_tax_nonnegative CHECK (tax_amount >= 0),
    CONSTRAINT chk_purchase_orders_total_nonnegative CHECK (total_amount >= 0),
    CONSTRAINT chk_purchase_orders_total_consistent CHECK (total_amount = subtotal + tax_amount),
    CONSTRAINT chk_purchase_orders_status CHECK
        (status IN ('CREATED', 'SENT', 'PARTIALLY_BILLED', 'COMPLETED', 'CANCELLED')),
    CONSTRAINT uq_purchase_orders_id_vendor UNIQUE (id, vendor_id)
);

CREATE INDEX idx_purchase_orders_vendor_status ON purchase_orders (vendor_id, status);
CREATE INDEX idx_purchase_orders_created_at ON purchase_orders (created_at DESC);

CREATE TABLE purchase_order_items (
    id UUID PRIMARY KEY,
    purchase_order_id UUID NOT NULL,
    item_name VARCHAR(150) NOT NULL,
    description TEXT,
    quantity NUMERIC(12, 2) NOT NULL,
    unit_price NUMERIC(15, 2) NOT NULL,
    tax_rate NUMERIC(5, 2) NOT NULL DEFAULT 0.00,
    tax_amount NUMERIC(15, 2) NOT NULL DEFAULT 0.00,
    line_total NUMERIC(15, 2) NOT NULL,
    CONSTRAINT fk_purchase_order_items_order FOREIGN KEY (purchase_order_id)
        REFERENCES purchase_orders(id) ON DELETE CASCADE,
    CONSTRAINT chk_purchase_order_items_quantity_positive CHECK (quantity > 0),
    CONSTRAINT chk_purchase_order_items_unit_price_nonnegative CHECK (unit_price >= 0),
    CONSTRAINT chk_purchase_order_items_tax_rate_nonnegative CHECK (tax_rate >= 0),
    CONSTRAINT chk_purchase_order_items_tax_amount_nonnegative CHECK (tax_amount >= 0),
    CONSTRAINT chk_purchase_order_items_line_total_consistent CHECK
        (line_total = quantity * unit_price + tax_amount)
);

CREATE INDEX idx_purchase_order_items_order ON purchase_order_items (purchase_order_id);
