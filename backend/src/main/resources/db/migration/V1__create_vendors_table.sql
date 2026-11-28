
CREATE TABLE vendors (
                         id UUID PRIMARY KEY DEFAULT gen_random_uuid(),

                         company_name VARCHAR(255) NOT NULL,
                         contact_person VARCHAR(150),

                         email VARCHAR(255) NOT NULL,
                         phone VARCHAR(20),

                         gstin VARCHAR(15),

                         address TEXT,
                         city VARCHAR(100),
                         state VARCHAR(100),
                         pincode VARCHAR(10),

                         is_active BOOLEAN NOT NULL DEFAULT TRUE,

                         created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
                         updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,

                         CONSTRAINT uk_vendors_email UNIQUE (email),
                         CONSTRAINT uk_vendors_gstin UNIQUE (gstin)
);
