-- Add missing referential integrity and role check constraints
ALTER TABLE vendor_upload_links
    ADD CONSTRAINT fk_vendor_upload_links_created_by
        FOREIGN KEY (created_by) REFERENCES users(id);

ALTER TABLE users
    ADD CONSTRAINT chk_users_role
        CHECK (role IN ('EMPLOYEE', 'MANAGER', 'FINANCE', 'AUDITOR', 'ADMIN'));
