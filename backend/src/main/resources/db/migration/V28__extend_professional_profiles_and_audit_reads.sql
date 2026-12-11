ALTER TABLE agent_profiles
    ADD COLUMN experience_years SMALLINT CHECK (experience_years BETWEEN 0 AND 80),
    ADD COLUMN service_area VARCHAR(150),
    ADD COLUMN specialization VARCHAR(16) CHECK (specialization IN ('RESIDENTIAL', 'COMMERCIAL', 'BOTH')),
    ADD COLUMN business_phone VARCHAR(20),
    ADD COLUMN business_email VARCHAR(255),
    ADD COLUMN publish_business_contacts BOOLEAN NOT NULL DEFAULT FALSE;

CREATE INDEX ix_audit_history_order ON audit_logs (created_at DESC, id DESC);
