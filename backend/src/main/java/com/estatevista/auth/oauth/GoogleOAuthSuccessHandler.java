package com.estatevista.auth.oauth;

import java.io.IOException;

import com.estatevista.audit.AuditEventService;
import com.estatevista.audit.AuditEventService.GoogleOAuthOutcome;
import com.estatevista.auth.AuthenticatedSessionIssuer;
import com.estatevista.common.exception.ApiException;
import com.estatevista.common.exception.ErrorCode;
import com.estatevista.websocket.WebSocketSessionRevocationService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.client.authentication.OAuth2AuthenticationToken;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;
import org.springframework.security.web.authentication.AuthenticationSuccessHandler;
import org.springframework.security.web.csrf.CsrfTokenRepository;
import org.springframework.session.web.http.HttpSessionIdResolver;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

@Component
@ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
@ConditionalOnProperty(prefix = "app.auth.google", name = "enabled", havingValue = "true")
public class GoogleOAuthSuccessHandler implements AuthenticationSuccessHandler {
    private record Completed(AuthenticatedSessionIssuer.Issued session, boolean newAccount) {}

    private final GoogleOAuthAccountService accounts;
    private final AuthenticatedSessionIssuer sessions;
    private final CsrfTokenRepository csrfTokens;
    private final HttpSessionIdResolver cookies;
    private final WebSocketSessionRevocationService sockets;
    private final AuditEventService audit;
    private final TransactionTemplate transactions;

    public GoogleOAuthSuccessHandler(GoogleOAuthAccountService accounts, AuthenticatedSessionIssuer sessions,
            CsrfTokenRepository csrfTokens, HttpSessionIdResolver cookies, WebSocketSessionRevocationService sockets,
            AuditEventService audit, PlatformTransactionManager transactionManager) {
        this.accounts = accounts;
        this.sessions = sessions;
        this.csrfTokens = csrfTokens;
        this.cookies = cookies;
        this.sockets = sockets;
        this.audit = audit;
        this.transactions = new TransactionTemplate(transactionManager);
    }

    @Override
    public void onAuthenticationSuccess(HttpServletRequest request, HttpServletResponse response,
            Authentication authentication) throws IOException {
        GoogleOAuthAuthorizationRequests.restoreRequestContext(request);
        var link = GoogleOAuthAuthorizationRequests.link(request);
        String destination;
        try {
            if (!(authentication instanceof OAuth2AuthenticationToken token)
                    || !GoogleOAuthConstants.REGISTRATION_ID.equals(token.getAuthorizedClientRegistrationId())
                    || !(token.getPrincipal() instanceof OidcUser oidc)) {
                throw new ApiException(ErrorCode.UNAUTHORIZED, "Google authentication failed.");
            }
            var principal = new GoogleOAuthAccountService.GooglePrincipal(
                    oidc.getSubject(), oidc.getEmail(), Boolean.TRUE.equals(oidc.getClaims().get("email_verified")),
                    oidc.getGivenName(), oidc.getFamilyName());
            var previous = request.getSession(false);
            if (previous == null) throw new ApiException(ErrorCode.UNAUTHORIZED, "Google authentication failed.");
            var csrf = csrfTokens.generateToken(request);
            Completed completed = transactions.execute(status -> {
                var result = link == null ? accounts.authenticateOrRegister(principal)
                        : accounts.linkToExistingUser(link.userId(), principal);
                if (link != null && result.user().lifecycleRevision() != link.revision()) {
                    throw new ApiException(ErrorCode.UNAUTHORIZED, "Account authorization changed.");
                }
                var issued = sessions.issueAuthenticatedUser(result.user(), previous.getId(), csrf, false);
                var outcome = link != null ? GoogleOAuthOutcome.LINKED
                        : result.newAccount() ? GoogleOAuthOutcome.REGISTERED : GoogleOAuthOutcome.SIGNED_IN;
                audit.recordGoogleOAuthSuccessInTransaction(outcome, result.user().id());
                return new Completed(issued, result.newAccount());
            });
            cookies.setSessionId(request, response, completed.session().id());
            for (String revoked : completed.session().revoked()) {
                sockets.closeSocketsForSession(revoked, "SESSION_REPLACED");
            }
            destination = link != null ? "/dashboard/profile.html?googleLink=success"
                    : completed.newAccount() ? "/dashboard/profile.html?google=registered" : "/dashboard/profile.html";
        } catch (ApiException exception) {
            recordRejection(request, link);
            String code = switch (exception.getErrorCode()) {
                case CONFLICT -> "conflict";
                case FORBIDDEN -> "not_allowed";
                default -> "failed";
            };
            destination = failureLocation(link, code);
        } catch (RuntimeException exception) {
            recordRejection(request, link);
            LoggerFactory.getLogger(getClass()).warn("Google sign-in failed: {}", exception.getClass().getSimpleName());
            destination = failureLocation(link, "failed");
        }
        response.sendRedirect(destination);
    }

    static String failureLocation(GoogleOAuthAuthorizationRequests.LinkIntent link, String code) {
        return link == null ? "/login.html?oauthError=" + code : "/dashboard/profile.html?googleLink=" + code;
    }

    private void recordRejection(HttpServletRequest request, GoogleOAuthAuthorizationRequests.LinkIntent link) {
        audit.recordGoogleOAuth(link == null ? GoogleOAuthOutcome.SIGN_IN_REJECTED : GoogleOAuthOutcome.LINK_REJECTED,
                link == null ? null : link.userId(), request);
    }
}
