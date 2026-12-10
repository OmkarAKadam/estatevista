package com.estatevista.auth.oauth;

import java.io.IOException;

import com.estatevista.audit.AuditEventService;
import com.estatevista.audit.AuditEventService.GoogleOAuthOutcome;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.web.authentication.AuthenticationFailureHandler;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
@ConditionalOnProperty(prefix = "app.auth.google", name = "enabled", havingValue = "true")
public class GoogleOAuthFailureHandler implements AuthenticationFailureHandler {
    private final AuditEventService audit;

    public GoogleOAuthFailureHandler(AuditEventService audit) {
        this.audit = audit;
    }

    @Override
    public void onAuthenticationFailure(HttpServletRequest request, HttpServletResponse response,
            AuthenticationException exception) throws IOException {
        GoogleOAuthAuthorizationRequests.restoreRequestContext(request);
        var link = GoogleOAuthAuthorizationRequests.link(request);
        audit.recordGoogleOAuth(link == null ? GoogleOAuthOutcome.SIGN_IN_REJECTED : GoogleOAuthOutcome.LINK_REJECTED,
                link == null ? null : link.userId(), request);
        boolean expired = exception instanceof OAuth2AuthenticationException oauth
                && "expired_authorization_request".equals(oauth.getError().getErrorCode());
        response.sendRedirect(GoogleOAuthSuccessHandler.failureLocation(link, expired && link != null ? "expired" : "failed"));
    }
}
