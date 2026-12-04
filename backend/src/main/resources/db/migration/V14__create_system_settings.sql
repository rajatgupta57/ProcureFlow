CREATE TABLE IF NOT EXISTS system_settings (
    setting_key VARCHAR(100) PRIMARY KEY,
    value_type VARCHAR(30) NOT NULL,
    numeric_value NUMERIC(15, 2),
    text_value VARCHAR(255),
    description TEXT NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_by UUID REFERENCES users(id),
    CONSTRAINT chk_system_settings_value_type CHECK (value_type IN ('DECIMAL_INR', 'STRING', 'INTEGER', 'BOOLEAN')),
    CONSTRAINT chk_system_settings_decimal_inr CHECK (value_type <> 'DECIMAL_INR' OR numeric_value IS NOT NULL),
    CONSTRAINT chk_system_settings_rounding_tolerance_range CHECK (
        setting_key <> 'INVOICE_ROUNDING_TOLERANCE_INR'
        OR (numeric_value >= 0.00 AND numeric_value <= 10.00)
    )
);

INSERT INTO system_settings (
    setting_key,
    value_type,
    numeric_value,
    text_value,
    description,
    created_at,
    updated_at,
    updated_by
)
VALUES (
    'INVOICE_ROUNDING_TOLERANCE_INR',
    'DECIMAL_INR',
    0.50,
    NULL,
    'Maximum allowed INR rounding tolerance for invoice-to-PO monetary matching (0.00 to 10.00 INR).',
    NOW(),
    NOW(),
    NULL
)
ON CONFLICT (setting_key) DO NOTHING;
