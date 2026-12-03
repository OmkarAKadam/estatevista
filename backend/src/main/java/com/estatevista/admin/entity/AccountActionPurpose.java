package com.estatevista.admin.entity;

/**
 * Purpose of a one-time account action token.
 *
 * <p>Only activation is issued in Stage 8.4. The reusable
 * {@code POST /auth/reset-password} contract is purpose-scoped so a future
 * password-reset flow cannot be confused with activation.</p>
 */
public enum AccountActionPurpose {
    ACCOUNT_ACTIVATION
}
