CREATE TABLE property_visits (
    id UUID PRIMARY KEY,
    property_id UUID NOT NULL REFERENCES properties(id) ON DELETE RESTRICT,
    buyer_id UUID NOT NULL REFERENCES users(id) ON DELETE RESTRICT,
    agent_id UUID NOT NULL REFERENCES users(id) ON DELETE RESTRICT,
    status VARCHAR(24) NOT NULL CHECK (status IN
        ('PENDING', 'CONFIRMED', 'RESCHEDULE_PROPOSED', 'DECLINED', 'CANCELLED', 'COMPLETED')),
    requested_at TIMESTAMPTZ NOT NULL,
    proposed_at TIMESTAMPTZ,
    scheduled_at TIMESTAMPTZ,
    message VARCHAR(500),
    reason VARCHAR(500),
    revision INTEGER NOT NULL DEFAULT 0 CHECK (revision >= 0),
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL,
    CHECK (buyer_id <> agent_id),
    CHECK (status <> 'RESCHEDULE_PROPOSED' OR proposed_at IS NOT NULL),
    CHECK (status NOT IN ('CONFIRMED', 'COMPLETED') OR scheduled_at IS NOT NULL),
    CHECK (status <> 'DECLINED' OR NULLIF(btrim(reason), '') IS NOT NULL)
);
CREATE UNIQUE INDEX uk_visits_active_buyer_property ON property_visits (buyer_id, property_id)
    WHERE status IN ('PENDING', 'CONFIRMED', 'RESCHEDULE_PROPOSED');
CREATE INDEX ix_visits_property ON property_visits (property_id);
CREATE INDEX ix_visits_buyer_history ON property_visits (buyer_id, created_at DESC, id DESC);
CREATE INDEX ix_visits_agent_history ON property_visits (agent_id, created_at DESC, id DESC);
CREATE INDEX ix_visits_agent_confirmed ON property_visits (agent_id, scheduled_at)
    WHERE status = 'CONFIRMED';
