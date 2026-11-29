CREATE TABLE manager_approval_decisions (
    id UUID PRIMARY KEY,
    purchase_request_id UUID NOT NULL UNIQUE,
    manager_id UUID NOT NULL,
    decision VARCHAR(20) NOT NULL,
    reason TEXT,
    decided_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT fk_approval_decisions_request FOREIGN KEY (purchase_request_id)
        REFERENCES purchase_requests(id),
    CONSTRAINT fk_approval_decisions_manager FOREIGN KEY (manager_id)
        REFERENCES users(id),
    CONSTRAINT chk_approval_decisions_decision CHECK (decision IN ('APPROVED', 'REJECTED')),
    CONSTRAINT chk_approval_decisions_rejection_reason CHECK
        (decision <> 'REJECTED' OR (reason IS NOT NULL AND length(btrim(reason)) > 0))
);

CREATE INDEX idx_approval_decisions_manager_time
    ON manager_approval_decisions (manager_id, decided_at DESC);
