package com.estatevista.admin.service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;

import com.estatevista.admin.entity.AccountActionPurpose;
import com.estatevista.admin.entity.AccountActionToken;
import com.estatevista.admin.repository.AccountActionTokenRepository;
import com.estatevista.user.entity.User;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Issues one-time purpose-scoped account action tokens.
 *
 * <p>The raw token is 256 bits from {@link SecureRandom}, encoded as URL-safe
 * Base64 without padding. Only its SHA-256 hex digest is persisted. The raw
 * value is returned to the caller exactly once and is never logged.</p>
 */
@Service
public class AccountActionTokenService {

    public static final Duration ACTIVATION_TTL = Duration.ofHours(72);

    private static final SecureRandom RANDOM = new SecureRandom();
    private static final int TOKEN_BYTES = 32;

    private final AccountActionTokenRepository tokens;

    public AccountActionTokenService(AccountActionTokenRepository tokens) {
        this.tokens = tokens;
    }

    /**
     * Creates an {@code ACCOUNT_ACTIVATION} token for the target account.
     * Callers must be inside the transaction that created or selected the target.
     */
    @Transactional
    public IssuedToken issueActivation(User target, User issuedBy) {
        return issue(target, issuedBy, AccountActionPurpose.ACCOUNT_ACTIVATION, ACTIVATION_TTL);
    }

    @Transactional(propagation = org.springframework.transaction.annotation.Propagation.MANDATORY)
    public IssuedToken issue(User target, User issuedBy, AccountActionPurpose purpose, Duration ttl) {
        byte[] raw = new byte[TOKEN_BYTES];
        RANDOM.nextBytes(raw);
        String rawToken = Base64.getUrlEncoder().withoutPadding().encodeToString(raw);
        Instant expiresAt = Instant.now().plus(ttl);

        AccountActionToken token = new AccountActionToken();
        token.setUser(target);
        token.setPurpose(purpose);
        token.setTokenHash(hash(rawToken));
        token.setIssuedBy(issuedBy);
        token.setExpiresAt(expiresAt);
        tokens.saveAndFlush(token);

        return new IssuedToken(rawToken, expiresAt);
    }

    public boolean awaitingInitialization(User user) {
        var purpose = AccountActionPurpose.ACCOUNT_ACTIVATION;
        return tokens.existsByUserIdAndPurpose(user.getId(), purpose)
                && !tokens.existsByUserIdAndPurposeAndUsedAtIsNotNull(user.getId(), purpose);
    }

    public IssuedToken reissueActivation(User target, User issuedBy) {
        if (target.getAccountStatus() != com.estatevista.user.entity.AccountStatus.INACTIVE
                || !awaitingInitialization(target)) {
            throw new com.estatevista.common.exception.ApiException(
                    com.estatevista.common.exception.ErrorCode.CONFLICT,
                    "The account is not awaiting credential initialization");
        }
        tokens.revokeOutstanding(
                target.getId(), AccountActionPurpose.ACCOUNT_ACTIVATION, Instant.now());
        return issueActivation(target, issuedBy);
    }

    /** SHA-256 hex digest of the raw token; the only value stored at rest. */
    public static String hash(String rawToken) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest(rawToken.getBytes(StandardCharsets.UTF_8));
            StringBuilder result = new StringBuilder(digest.length * 2);
            for (byte value : digest) {
                result.append(String.format("%02x", value));
            }
            return result.toString();
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 is required for account tokens", exception);
        }
    }

    /** One-time raw token and its server-owned expiry. */
    public record IssuedToken(String rawToken, Instant expiresAt) {
        @Override
        public String toString() {
            return "IssuedToken[rawToken=[redacted], expiresAt=" + expiresAt + "]";
        }
    }
}
