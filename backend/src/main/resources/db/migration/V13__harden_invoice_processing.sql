ALTER TABLE invoice_extracted_items
    ADD COLUMN IF NOT EXISTS purchase_order_item_id UUID REFERENCES purchase_order_items(id);

CREATE INDEX IF NOT EXISTS idx_invoice_extracted_items_po_item
    ON invoice_extracted_items(purchase_order_item_id);

ALTER TABLE invoice_extractions
    ADD COLUMN IF NOT EXISTS version BIGINT NOT NULL DEFAULT 0;
