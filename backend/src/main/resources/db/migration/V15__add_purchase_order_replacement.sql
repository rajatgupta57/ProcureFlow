ALTER TABLE purchase_orders
    DROP CONSTRAINT IF EXISTS purchase_orders_purchase_request_id_key;

ALTER TABLE purchase_orders
    ADD COLUMN IF NOT EXISTS replaces_purchase_order_id UUID REFERENCES purchase_orders(id);

CREATE UNIQUE INDEX IF NOT EXISTS uq_po_active_per_request
    ON purchase_orders (purchase_request_id)
    WHERE status <> 'CANCELLED';

CREATE UNIQUE INDEX IF NOT EXISTS uq_po_active_replacement
    ON purchase_orders (replaces_purchase_order_id)
    WHERE replaces_purchase_order_id IS NOT NULL AND status <> 'CANCELLED';

CREATE INDEX IF NOT EXISTS idx_purchase_orders_replaces
    ON purchase_orders (replaces_purchase_order_id);
