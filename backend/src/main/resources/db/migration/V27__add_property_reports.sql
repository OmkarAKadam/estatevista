CREATE TABLE property_reports (
    id UUID PRIMARY KEY,
    property_id UUID NOT NULL REFERENCES properties(id) ON DELETE RESTRICT,
    buyer_id UUID NOT NULL REFERENCES users(id) ON DELETE RESTRICT,
    category VARCHAR(32) NOT NULL CHECK (category IN ('MISLEADING_INFORMATION', 'FRAUDULENT_LISTING',
        'INAPPROPRIATE_IMAGES', 'DUPLICATE_LISTING', 'NO_LONGER_AVAILABLE', 'INCORRECT_LOCATION', 'OTHER')),
    description VARCHAR(1000),
    status VARCHAR(16) NOT NULL CHECK (status IN ('PENDING', 'UNDER_REVIEW', 'RESOLVED', 'DISMISSED')),
    outcome VARCHAR(20) CHECK (outcome IN ('RESOLVED', 'DISMISSED', 'WARNING', 'UNPUBLISHED')),
    resolution_reason VARCHAR(500),
    reviewed_at TIMESTAMPTZ,
    resolved_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL,
    CHECK (category <> 'OTHER' OR NULLIF(btrim(description), '') IS NOT NULL),
    CHECK ((status IN ('RESOLVED', 'DISMISSED')) = (outcome IS NOT NULL)),
    CHECK ((outcome IS NULL AND resolved_at IS NULL AND resolution_reason IS NULL)
        OR (outcome IS NOT NULL AND resolved_at IS NOT NULL AND NULLIF(btrim(resolution_reason), '') IS NOT NULL)),
    CHECK ((status = 'DISMISSED') = (outcome IS NOT DISTINCT FROM 'DISMISSED'))
);
CREATE UNIQUE INDEX uk_reports_active_buyer_property ON property_reports (buyer_id, property_id)
    WHERE status IN ('PENDING', 'UNDER_REVIEW');
CREATE INDEX ix_reports_buyer_history ON property_reports (buyer_id, created_at DESC, id DESC);
CREATE INDEX ix_reports_property_history ON property_reports (property_id, created_at DESC, id DESC);
CREATE INDEX ix_reports_status_history ON property_reports (status, created_at DESC, id DESC);
