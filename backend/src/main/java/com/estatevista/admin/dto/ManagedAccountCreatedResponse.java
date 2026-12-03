package com.estatevista.admin.dto;

import java.time.Instant;

/**
 * Creation response for a newly provisioned {@code AGENT} or {@code ADMIN}.
 *
 * <p>{@code activationToken} is the raw 256-bit token and is returned exactly
 * once here because no email provider is configured. It is never returned by a
 * list or detail route, never logged, and never persisted in plaintext. The
 * response must be delivered with {@code Cache-Control: no-store}.</p>
 */
public record ManagedAccountCreatedResponse(
        ManagedAccountResponse account,
        String activationToken,
        Instant activationExpiresAt) {

    @Override
    public String toString() {
        return "ManagedAccountCreatedResponse[accountId=" + account.id()
                + ", activationToken=[redacted], activationExpiresAt=" + activationExpiresAt + "]";
    }
}
