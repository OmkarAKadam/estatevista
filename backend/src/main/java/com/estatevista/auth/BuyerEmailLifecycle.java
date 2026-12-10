package com.estatevista.auth;

import static com.estatevista.admin.entity.AccountActionPurpose.BUYER_ACTIVATION;
import static com.estatevista.admin.entity.AccountActionPurpose.BUYER_PASSWORD_RECOVERY;

import java.time.Duration;
import java.time.Instant;

import com.estatevista.admin.entity.AccountActionPurpose;
import com.estatevista.admin.entity.AccountActionToken;
import com.estatevista.admin.repository.AccountActionTokenRepository;
import com.estatevista.admin.service.AccountActionTokenService;
import com.estatevista.audit.AuditEventService;
import com.estatevista.auth.validation.PasswordPolicy;
import com.estatevista.common.exception.ApiException;
import com.estatevista.common.exception.ErrorCode;
import com.estatevista.email.EmailTemplates.Action;
import com.estatevista.email.TransactionalEmailService;
import com.estatevista.user.entity.AccountStatus;
import com.estatevista.user.entity.User;
import com.estatevista.user.repository.UserRepository;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class BuyerEmailLifecycle {
    private static final Duration COOLDOWN = Duration.ofMinutes(1);
    private static final Duration RECOVERY_TTL = Duration.ofMinutes(30);
    private final UserRepository users;
    private final AccountActionTokenRepository tokens;
    private final AccountActionTokenService issuance;
    private final TransactionalEmailService email;
    private final AuditEventService audit;
    private final PasswordEncoder passwords;
    private final AccountSessionRevocation sessions;

    public BuyerEmailLifecycle(UserRepository users, AccountActionTokenRepository tokens,
            AccountActionTokenService issuance, TransactionalEmailService email, AuditEventService audit,
            PasswordEncoder passwords, AccountSessionRevocation sessions) {
        this.users = users;
        this.tokens = tokens;
        this.issuance = issuance;
        this.email = email;
        this.audit = audit;
        this.passwords = passwords;
        this.sessions = sessions;
    }

    public boolean activationRequired() {
        if (!email.allowManualActivation()) email.requireEnabled();
        return email.enabled();
    }

    public void sendInitialActivation(User user) {
        issue(user, BUYER_ACTIVATION);
    }

    @Transactional
    public void request(String address, boolean recovery) {
        var purpose = recovery ? BUYER_PASSWORD_RECOVERY : BUYER_ACTIVATION;
        var candidate = users.findByEmailForLogin(address).orElse(null);
        if (!eligible(candidate, purpose)) return;
        if (!recovery && !tokens.existsByUserIdAndPurpose(candidate.getId(), BUYER_ACTIVATION)) return;
        Instant now = Instant.now();
        if (tokens.existsByUserIdAndPurposeAndCreatedAtAfter(candidate.getId(), purpose, now.minus(COOLDOWN))) return;
        tokens.revokeOutstanding(candidate.getId(), purpose, now);
        issue(candidate, purpose);
    }

    @Transactional
    public void activate(String raw) {
        AccountActionToken token = redeem(raw, BUYER_ACTIVATION);
        User user = token.getUser();
        Instant now = Instant.now();
        user.setEmailVerifiedAt(now);
        user.setAccountStatus(AccountStatus.ACTIVE);
        token.setUsedAt(now);
        audit.recordAccountActivatedInTransaction(user.getId());
    }

    @Transactional
    public void recover(String raw, String password) {
        AccountActionToken token = redeem(raw, BUYER_PASSWORD_RECOVERY);
        User user = token.getUser();
        PasswordPolicy.rejectBreachedPassword(password);
        PasswordPolicy.rejectContextWords(password, user.getEmail(), user.getFirstName(), user.getLastName());
        boolean establishing = user.getPasswordHash() == null;
        String encoded = passwords.encode(password);
        Instant now = Instant.now();
        if (!token.isUsableAt(now)) throw invalid();
        user.setPasswordHash(encoded);
        token.setUsedAt(now);
        audit.recordBuyerPasswordUpdatedInTransaction(user.getId(), establishing);
        sessions.revoke(user.getId());
    }

    private void issue(User user, AccountActionPurpose purpose) {
        boolean recovery = purpose == BUYER_PASSWORD_RECOVERY;
        var token = issuance.issue(user, null, purpose, recovery ? RECOVERY_TTL : AccountActionTokenService.ACTIVATION_TTL);
        var action = recovery ? (user.getPasswordHash() == null ? Action.PASSWORD_ESTABLISHMENT : Action.PASSWORD_RECOVERY)
                : Action.BUYER_ACTIVATION;
        audit.recordAccountEmailQueuedInTransaction(user.getId());
        email.sendAfterCommit(user, action, token);
    }

    private AccountActionToken redeem(String raw, AccountActionPurpose purpose) {
        if (!raw.matches("[A-Za-z0-9_-]{43}")) throw invalid();
        String hash = AccountActionTokenService.hash(raw);
        // Match purpose first, then lock in the same account-first order used by reissue.
        var account = tokens.findTarget(hash, purpose).flatMap(users::findByIdForUpdate).orElse(null);
        if (!eligible(account, purpose)) throw invalid();
        return tokens.findByTokenHashForUpdate(hash)
                .filter(token -> token.getPurpose() == purpose && token.isUsableAt(Instant.now()))
                .orElseThrow(this::invalid);
    }

    private static boolean eligible(User user, AccountActionPurpose purpose) {
        if (user == null || user.getRole() == null || !"BUYER".equals(user.getRole().getName())) return false;
        return purpose == BUYER_ACTIVATION
                ? user.getAccountStatus() == AccountStatus.INACTIVE && user.getEmailVerifiedAt() == null
                : user.getAccountStatus() == AccountStatus.ACTIVE && user.getEmailVerifiedAt() != null;
    }

    private ApiException invalid() {
        audit.recordAccountOperationRejected(null, null, "BUYER_EMAIL_ACTION", "TOKEN_NOT_USABLE");
        return new ApiException(ErrorCode.BAD_REQUEST, "The account link is invalid or has expired.");
    }
}
