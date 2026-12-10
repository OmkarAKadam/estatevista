-- Stage 3.1: external OAuth/OIDC identity links for existing EstateVista accounts.
-- Stores only provider identity metadata needed for authentication/linking.
-- No access tokens, refresh tokens, or raw ID tokens are persisted.

CREATE TABLE user_external_identities (
    id UUID PRIMARY KEY,
    user_id UUID NOT NULL,
    provider VARCHAR(30) NOT NULL,
    provider_subject VARCHAR(255) NOT NULL,
    provider_email VARCHAR(255),
    provider_email_verified BOOLEAN NOT NULL DEFAULT FALSE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    last_authenticated_at TIMESTAMPTZ,
    CONSTRAINT fk_user_external_identities_user FOREIGN KEY (user_id)
        REFERENCES users (id) ON DELETE CASCADE,
    CONSTRAINT ck_user_external_identities_provider CHECK (provider IN ('GOOGLE')),
    CONSTRAINT uk_user_external_identities_provider_subject UNIQUE (provider, provider_subject),
    CONSTRAINT uk_user_external_identities_user_provider UNIQUE (user_id, provider)
);

CREATE INDEX idx_user_external_identities_user_id ON user_external_identities (user_id);
CREATE INDEX idx_user_external_identities_provider_email ON user_external_identities (LOWER(provider_email));

-- Allow Google-only accounts to have no local password hash. Password login remains
-- impossible for rows with NULL password_hash because verification requires a hash.
ALTER TABLE users ALTER COLUMN password_hash DROP NOT NULL;
