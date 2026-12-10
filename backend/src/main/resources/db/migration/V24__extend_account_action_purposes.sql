ALTER TABLE account_action_tokens DROP CONSTRAINT ck_account_action_tokens_purpose;
ALTER TABLE account_action_tokens ADD CONSTRAINT ck_account_action_tokens_purpose
    CHECK (purpose IN ('ACCOUNT_ACTIVATION', 'BUYER_ACTIVATION', 'BUYER_PASSWORD_RECOVERY'));

CREATE INDEX idx_account_action_tokens_recent_issue
    ON account_action_tokens (user_id, purpose, created_at DESC);
