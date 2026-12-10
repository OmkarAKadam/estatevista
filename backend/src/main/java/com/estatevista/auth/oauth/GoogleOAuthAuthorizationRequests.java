package com.estatevista.auth.oauth;

import java.io.Serializable;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import com.estatevista.authorization.SessionAuthenticationToken;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.client.web.AuthorizationRequestRepository;
import org.springframework.security.oauth2.client.web.HttpSessionOAuth2AuthorizationRequestRepository;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.oauth2.core.endpoint.OAuth2AuthorizationRequest;

/** Adds EstateVista link intent to Spring Security's session-bound authorization request. */
final class GoogleOAuthAuthorizationRequests implements AuthorizationRequestRepository<OAuth2AuthorizationRequest> {
    static final String PENDING_LINK = GoogleOAuthAuthorizationRequests.class.getName() + ".pendingLink";
    private static final String LINK = GoogleOAuthAuthorizationRequests.class.getName() + ".link";
    private static final String ORIGINAL_CONTEXT = GoogleOAuthAuthorizationRequests.class.getName() + ".context";
    private static final String EXPIRES_AT = GoogleOAuthAuthorizationRequests.class.getName() + ".expiresAt";

    record LinkIntent(UUID userId, long revision, String sessionId, Instant expiresAt) implements Serializable {
        boolean matches(HttpServletRequest request, SecurityContext context) {
            var session = request.getSession(false);
            return session != null && sessionId.equals(session.getId())
                    && context.getAuthentication() instanceof SessionAuthenticationToken token
                    && userId.toString().equals(token.getName()) && revision == token.lifecycleRevision();
        }
    }

    private final List<String> allowedOrigins;
    private final GoogleAuthProperties properties;
    private final HttpSessionOAuth2AuthorizationRequestRepository delegate =
            new HttpSessionOAuth2AuthorizationRequestRepository();

    GoogleOAuthAuthorizationRequests(List<String> allowedOrigins, GoogleAuthProperties properties) {
        this.allowedOrigins = allowedOrigins;
        this.properties = properties;
    }

    @Override
    public OAuth2AuthorizationRequest loadAuthorizationRequest(HttpServletRequest request) {
        return delegate.loadAuthorizationRequest(request);
    }

    @Override
    public void saveAuthorizationRequest(OAuth2AuthorizationRequest authorization, HttpServletRequest request,
            HttpServletResponse response) {
        if (authorization == null) {
            delegate.saveAuthorizationRequest(null, request, response);
            return;
        }
        String callback = authorization.getRedirectUri();
        String origin = callback.substring(0, callback.length() - GoogleOAuthConstants.CALLBACK_PATH.length());
        if (!GoogleAuthProperties.isSafeOrigin(origin)
                || (properties.hasPublicBaseUrl() ? !origin.equals(properties.publicBaseUrl()) : !allowedOrigins.contains(origin))) {
            throw new OAuth2AuthenticationException("invalid_callback_origin");
        }
        var builder = OAuth2AuthorizationRequest.from(authorization)
                .attributes(attributes -> attributes.put(EXPIRES_AT, Instant.now().plusSeconds(600)));
        if (request.getParameter("link") != null) {
            var session = request.getSession(false);
            Object pending = session == null ? null : session.getAttribute(PENDING_LINK);
            if (session != null) session.removeAttribute(PENDING_LINK);
            if (!(pending instanceof LinkIntent link) || !link.expiresAt().isAfter(Instant.now())
                    || !link.matches(request, SecurityContextHolder.getContext())) {
                throw new OAuth2AuthenticationException("invalid_link_intent");
            }
            builder.attributes(attributes -> attributes.put(LINK, link));
        }
        delegate.saveAuthorizationRequest(builder.build(), request, response);
    }

    @Override
    public OAuth2AuthorizationRequest removeAuthorizationRequest(HttpServletRequest request, HttpServletResponse response) {
        var authorization = delegate.removeAuthorizationRequest(request, response);
        if (authorization == null) return null;
        request.setAttribute(ORIGINAL_CONTEXT, SecurityContextHolder.getContext());
        LinkIntent link = authorization.getAttribute(LINK);
        if (link != null) request.setAttribute(LINK, link);
        Instant expiresAt = authorization.getAttribute(EXPIRES_AT);
        if (expiresAt == null || !expiresAt.isAfter(Instant.now())) {
            throw new OAuth2AuthenticationException("expired_authorization_request");
        }
        if (link != null && (!link.expiresAt().isAfter(Instant.now())
                || !link.matches(request, SecurityContextHolder.getContext()))) {
            throw new OAuth2AuthenticationException("invalid_link_intent");
        }
        return authorization;
    }

    static LinkIntent link(HttpServletRequest request) {
        return (LinkIntent) request.getAttribute(LINK);
    }

    static void restoreRequestContext(HttpServletRequest request) {
        if (request.getAttribute(ORIGINAL_CONTEXT) instanceof SecurityContext context) {
            SecurityContextHolder.setContext(context);
        } else {
            SecurityContextHolder.clearContext();
        }
    }
}
