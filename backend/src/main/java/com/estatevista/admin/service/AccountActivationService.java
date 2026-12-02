package com.estatevista.admin.service;

import java.time.Instant;

import com.estatevista.admin.dto.ResetPasswordRequest;
import com.estatevista.admin.entity.AccountActionPurpose;
import com.estatevista.admin.entity.AccountActionToken;
import com.estatevista.admin.repository.AccountActionTokenRepository;
import com.estatevista.audit.AuditEventService;
import com.estatevista.auth.validation.PasswordPolicy;
import com.estatevista.common.exception.ApiException;
import com.estatevista.common.exception.ErrorCode;
import com.estatevista.user.entity.AccountStatus;
import com.estatevista.user.entity.User;
import com.estatevista.user.repository.UserRepository;

import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Redeems a purpose-scoped {@code ACCOUNT_ACTIVATION} token.
 *
 * <p>Only an {@code INACTIVE} {@code AGENT} or {@code ADMIN} may be activated.
 * A {@code SUSPENDED} target is rejected so activation cannot bypass a
 * suspension. The token is locked for the duration of the transaction, marked
 * used only on success, and the chosen password passes the same policy and
 * encoder as registration. No session is created.</p>
 */
@Service
public class AccountActivationService {

    private static final String INVALID_TOKEN_MESSAGE =
            "The activation token is invalid or has expired";

    private final AccountActionTokenRepository tokens;
    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final AuditEventService audit;
    private final PrivilegedAccountLock lock;
    private final AccountActionTokenService actionTokens;

    public AccountActivationService(
            AccountActionTokenRepository tokens,
            UserRepository userRepository,
            PasswordEncoder passwordEncoder,
            AuditEventService audit, PrivilegedAccountLock lock, AccountActionTokenService actionTokens) {
        this.tokens = tokens;
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.audit = audit;
        this.lock = lock;
        this.actionTokens = actionTokens;
    }

    @Transactional
    public void activate(ResetPasswordRequest request) {
        lock.acquire();
        String tokenHash = AccountActionTokenService.hash(request.getToken());
        AccountActionToken token = tokens.findByTokenHashForUpdate(tokenHash).orElse(null);

        Instant now = Instant.now();
        if (token == null) {
            reject(null, "INVALID_TOKEN");
            throw invalidToken();
        }
        User user = token.getUser();
        if (token.getPurpose() != AccountActionPurpose.ACCOUNT_ACTIVATION
                || !token.isUsableAt(now)
                || user == null
                || !actionTokens.awaitingInitialization(user)
                || user.getAccountStatus() != AccountStatus.INACTIVE
                || user.getRole() == null
                || !isActivatableRole(user.getRole().getName())) {
            reject(user == null ? null : user.getId(), "TOKEN_NOT_USABLE");
            throw invalidToken();
        }

        try {
            PasswordPolicy.rejectBreachedPassword(request.getNewPassword());
            PasswordPolicy.rejectContextWords(
                    request.getNewPassword(),
                    user.getEmail(),
                    user.getFirstName(),
                    user.getLastName());
        } catch (ApiException exception) {
            reject(user.getId(), "PASSWORD_POLICY");
            throw exception;
        }

        user.setPasswordHash(passwordEncoder.encode(request.getNewPassword()));
        Instant completedAt = Instant.now();
        if (!token.isUsableAt(completedAt)) {
            reject(user.getId(), "TOKEN_EXPIRED");
            throw invalidToken();
        }
        user.setAccountStatus(AccountStatus.ACTIVE);
        token.setUsedAt(completedAt);
        userRepository.save(user);
        tokens.save(token);
        audit.recordAccountActivatedInTransaction(user.getId());
    }

    private static boolean isActivatableRole(String roleName) {
        return OwnerAuthorizationService.ROLE_AGENT.equals(roleName)
                || OwnerAuthorizationService.ROLE_ADMIN.equals(roleName);
    }

    private void reject(java.util.UUID targetId, String reason) {
        audit.recordAccountOperationRejected(null, targetId, "ACTIVATION", reason);
    }

    private static ApiException invalidToken() {
        return new ApiException(ErrorCode.BAD_REQUEST, INVALID_TOKEN_MESSAGE);
    }
}
