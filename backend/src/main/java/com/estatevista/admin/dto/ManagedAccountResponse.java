package com.estatevista.admin.dto;

import java.time.Instant;
import java.util.UUID;

/**
 * Owner-only view of a managed account.
 *
 * <p>Buyer accounts are never represented by this type. The payload contains no
 * password hash, token, session identifier, or audit snapshot. Email and phone
 * are returned only to the authorized owner because this surface is reserved
 * for privileged account administration.</p>
 */
public record ManagedAccountResponse(
        UUID id,
        String role,
        String firstName,
        String lastName,
        String email,
        String phone,
        String accountStatus,
        boolean owner,
        String agencyName,
        String bio,
        Instant lastLoginAt,
        Instant createdAt) {
}
