package com.estatevista.websocket;

import java.util.Map;
import java.util.Optional;

import com.estatevista.authorization.AccountAuthorizationService;
import com.estatevista.authorization.AuthenticatedAccount;
import com.estatevista.authorization.PlatformRole;
import com.estatevista.config.SecureCsrfTokenRepository;
import com.estatevista.auth.AuthenticatedSessionPolicy;
import com.estatevista.authorization.SessionAuthenticationToken;

import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.security.core.Authentication;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.session.Session;
import org.springframework.session.jdbc.JdbcIndexedSessionRepository;
import org.springframework.stereotype.Service;

/**
 * Authoritative Spring Session JDBC validation for WebSocket connections.
 *
 * Each boundary checks the current persisted lease. Repository failure fails closed.
 */
@ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
@Service
public final class AuthoritativeSessionValidator {

    public enum Reason {
        OK,
        MISSING_SESSION,
        EXPIRED_SESSION,
        PRINCIPAL_MISMATCH,
        ACCOUNT_UNAVAILABLE,
        ROLE_NOT_ELIGIBLE,
        BINDING_MISMATCH,
        VALIDATION_FAILURE
    }

    public record ValidationResult(boolean valid, Reason reason, PlatformRole role) {
        static ValidationResult ok(PlatformRole role) {
            return new ValidationResult(true, Reason.OK, role);
        }

        static ValidationResult invalid(Reason reason) {
            return new ValidationResult(false, reason, null);
        }
    }

    private final JdbcIndexedSessionRepository sessionRepository;
    private final AccountAuthorizationService accounts;
    private final AuthenticatedSessionPolicy policy;

    public AuthoritativeSessionValidator(
            JdbcIndexedSessionRepository sessionRepository,
            AccountAuthorizationService accounts,
            AuthenticatedSessionPolicy policy) {
        this.sessionRepository = sessionRepository;
        this.accounts = accounts;
        this.policy = policy;
    }

    /** Validates existence, expiry, identity, account status and chat role. */
    public ValidationResult validate(
            String sessionId, String expectedUserId, String expectedBinding, boolean allowCached) {
        if (sessionId == null || sessionId.isBlank()
                || expectedUserId == null || expectedUserId.isBlank()) {
            return ValidationResult.invalid(Reason.MISSING_SESSION);
        }
        Session session;
        try {
            session = sessionRepository.findById(sessionId);
        } catch (RuntimeException exception) {
            return ValidationResult.invalid(Reason.VALIDATION_FAILURE);
        }
        if (session == null) {
            return ValidationResult.invalid(Reason.MISSING_SESSION);
        }
        if (session.isExpired()) {
            deleteSession(sessionId);
            return ValidationResult.invalid(Reason.EXPIRED_SESSION);
        }

        Object context = session.getAttribute(HttpSessionSecurityContextRepository.SPRING_SECURITY_CONTEXT_KEY);
        Authentication authentication = context instanceof org.springframework.security.core.context.SecurityContext sc
                ? sc.getAuthentication() : null;
        if (authentication == null || !authentication.isAuthenticated()
                || !expectedUserId.equals(authentication.getName())) {
            return ValidationResult.invalid(Reason.PRINCIPAL_MISMATCH);
        }

        Optional<AuthenticatedAccount> account = accounts.resolve(authentication);
        if (account.isEmpty()) {
            return ValidationResult.invalid(Reason.ACCOUNT_UNAVAILABLE);
        }
        PlatformRole role = account.get().role();
        if (role != PlatformRole.BUYER && role != PlatformRole.AGENT) {
            return ValidationResult.invalid(Reason.ROLE_NOT_ELIGIBLE);
        }
        if (expectedBinding != null
                && !expectedBinding.equals(session.getAttribute(WebSocketSessionAttributes.SESSION_BINDING))) {
            return ValidationResult.invalid(Reason.BINDING_MISMATCH);
        }

        try {
            if (!(authentication instanceof SessionAuthenticationToken token) || !policy.valid(sessionId, token, role)) {
                deleteSession(sessionId);
                return ValidationResult.invalid(Reason.EXPIRED_SESSION);
            }
        } catch (RuntimeException exception) {
            return ValidationResult.invalid(Reason.VALIDATION_FAILURE);
        }
        return ValidationResult.ok(role);
    }

    /** Returns the authoritative session-bound CSRF value, never a generated fallback. */
    public String csrfToken(String sessionId) {
        if (sessionId == null || sessionId.isBlank()) {
            return null;
        }
        try {
            Session session = sessionRepository.findById(sessionId);
            if (session == null || session.isExpired()) {
                return null;
            }
            Object token = session.getAttribute(SecureCsrfTokenRepository.CSRF_SESSION_ATTRIBUTE_NAME);
            return token instanceof CsrfToken csrfToken ? csrfToken.getToken() : null;
        } catch (RuntimeException exception) {
            return null;
        }
    }

    public Map<String, ? extends Session> sessionsForPrincipal(String userId) {
        return sessionRepository.findByPrincipalName(userId);
    }

    public void deleteSession(String sessionId) {
        if (sessionId == null || sessionId.isBlank()) {
            return;
        }
        try {
            sessionRepository.deleteById(sessionId);
        } catch (RuntimeException exception) {
            // The authoritative check already failed. A later JDBC cleanup may remove the row.
        }
    }
}
