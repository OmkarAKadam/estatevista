-- Stage 8.4 privileged account management.
-- Source: docs/STAGE_8_DECISION_REGISTER.md S8-D16 and S8-D18.
--
-- Additive and data-preserving. V1-V19 remain byte-for-byte unchanged.
-- This migration introduces only the two approved stores:
--   * owner_authorizations: database-backed PLATFORM_OWNER capability grants.
--   * account_action_tokens: SHA-256 token hashes for one-time account actions.
--
-- No column is added to users, no role is added, no data is deleted, and no
-- destructive cascade is introduced. Raw tokens, passwords, and session
-- identifiers are never stored here.

CREATE TABLE owner_authorizations (
    id UUID PRIMARY KEY,
    user_id UUID NOT NULL,
    granted_by UUID,
    granted_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    revoked_by UUID,
    revoked_at TIMESTAMPTZ,
    CONSTRAINT uk_owner_authorizations_user UNIQUE (user_id),
    CONSTRAINT fk_owner_authorizations_user FOREIGN KEY (user_id)
        REFERENCES users (id) ON DELETE RESTRICT,
    CONSTRAINT fk_owner_authorizations_granted_by FOREIGN KEY (granted_by)
        REFERENCES users (id) ON DELETE SET NULL,
    CONSTRAINT fk_owner_authorizations_revoked_by FOREIGN KEY (revoked_by)
        REFERENCES users (id) ON DELETE SET NULL,
    CONSTRAINT ck_owner_authorizations_revocation CHECK (
        (revoked_at IS NULL AND revoked_by IS NULL) OR revoked_at IS NOT NULL
    )
);

-- Active-owner lookups are the authorization hot path.
CREATE INDEX idx_owner_authorizations_active
    ON owner_authorizations (user_id)
    WHERE revoked_at IS NULL;

CREATE TABLE account_action_tokens (
    id UUID PRIMARY KEY,
    user_id UUID NOT NULL,
    purpose VARCHAR(40) NOT NULL,
    token_hash VARCHAR(64) NOT NULL,
    issued_by UUID,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    expires_at TIMESTAMPTZ NOT NULL,
    used_at TIMESTAMPTZ,
    revoked_at TIMESTAMPTZ,
    CONSTRAINT ck_account_action_tokens_terminal CHECK (used_at IS NULL OR revoked_at IS NULL),
    CONSTRAINT uk_account_action_tokens_hash UNIQUE (token_hash),
    CONSTRAINT fk_account_action_tokens_user FOREIGN KEY (user_id)
        REFERENCES users (id) ON DELETE RESTRICT,
    CONSTRAINT fk_account_action_tokens_issued_by FOREIGN KEY (issued_by)
        REFERENCES users (id) ON DELETE SET NULL,
    CONSTRAINT ck_account_action_tokens_purpose CHECK (
        purpose = 'ACCOUNT_ACTIVATION'
    ),
    CONSTRAINT ck_account_action_tokens_expiry CHECK (expires_at > created_at)
);

CREATE INDEX idx_account_action_tokens_user_purpose
    ON account_action_tokens (user_id, purpose, used_at);

CREATE UNIQUE INDEX uk_account_action_tokens_outstanding
    ON account_action_tokens (user_id, purpose)
    WHERE used_at IS NULL AND revoked_at IS NULL;
