package com.estatevista.authorization;

import java.io.IOException;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Pattern;

import com.estatevista.auth.AuthenticatedSessionPolicy;
import com.estatevista.websocket.WebSocketSessionRevocationService;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import org.slf4j.LoggerFactory;
import org.springframework.security.authentication.InsufficientAuthenticationException;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.web.filter.OncePerRequestFilter;

/** Revalidates the account and persisted lease before granting session authority. */
public final class SessionAuthorizationFilter extends OncePerRequestFilter {

    private static final Pattern INTERACTIVE_READ = Pattern.compile(
            "/api/v1/(?:users/me|favorites(?:/.*)?|inquiries(?:/.*)?|"
            + "agents/me/(?:inquiries|properties)(?:/.*)?|"
            + "admin/(?:properties|inquiries)(?:/.*)?|admin/users/[^/]+)");
    private static final Pattern AUTOMATIC_READ_STATE =
            Pattern.compile("/api/v1/conversations/[^/]+/read-state");
    private static final Set<String> PUBLIC_API_POSTS = Set.of(
            "/api/v1/auth/login", "/api/v1/auth/register", "/api/v1/auth/reset-password",
            "/api/v1/auth/activation/resend", "/api/v1/auth/activation/confirm",
            "/api/v1/auth/recovery/request", "/api/v1/auth/recovery/complete", "/api/v1/contact");

    private final AccountAuthorizationService accounts;
    private final SecurityContextRepository repository;
    private final AuthenticatedSessionPolicy sessions;
    private final AuthenticationEntryPoint unauthorized;
    private final WebSocketSessionRevocationService sockets;

    public SessionAuthorizationFilter(AccountAuthorizationService accounts, SecurityContextRepository repository,
            AuthenticatedSessionPolicy sessions, AuthenticationEntryPoint unauthorized,
            WebSocketSessionRevocationService sockets) {
        this.accounts = accounts;
        this.repository = repository;
        this.sessions = sessions;
        this.unauthorized = unauthorized;
        this.sockets = sockets;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        var authentication = SecurityContextHolder.getContext().getAuthentication();
        if (!(authentication instanceof SessionAuthenticationToken token)) {
            chain.doFilter(request, response);
            return;
        }

        var session = request.getSession(false);
        String id = session == null ? null : session.getId();
        Optional<AuthenticatedAccount> account = accounts.resolve(token);
        if (account.isEmpty() || (sessions != null && !sessions.valid(id, token, account.get().role()))) {
            SecurityContextHolder.clearContext();
            if (session != null) {
                session.invalidate();
                if (sockets != null) sockets.closeSocketsForSession(id, WebSocketSessionRevocationService.REASON_SESSION_EXPIRED);
            } else {
                repository.saveContext(SecurityContextHolder.createEmptyContext(), request, response);
            }
            if (isProtected(request)) {
                unauthorized.commence(request, response, new InsufficientAuthenticationException("Session unavailable"));
            } else {
                chain.doFilter(request, response);
            }
            return;
        }

        var current = account.get();
        var refreshed = new SessionAuthenticationToken(current.id().toString(), current.authorities(),
                token.lifecycleRevision(), token.authenticatedAtMillis());
        var context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(refreshed);
        SecurityContextHolder.setContext(context);
        chain.doFilter(request, response);
        // Successful business requests alone qualify. The SQL guard rechecks
        // expiry at completion so an in-flight request cannot revive a lease.
        if (sessions != null && response.getStatus() >= 200 && response.getStatus() < 300
                && qualifies(request.getMethod(), path(request))) {
            try {
                sessions.touch(id, refreshed, current.role());
            } catch (RuntimeException exception) {
                LoggerFactory.getLogger(SessionAuthorizationFilter.class)
                        .warn("Session activity could not be recorded: {}", exception.getClass().getSimpleName());
            }
        }
    }

    static boolean qualifies(String method, String path) {
        if ("GET".equals(method)) return INTERACTIVE_READ.matcher(path).matches();
        return ("POST".equals(method) || "PATCH".equals(method) || "PUT".equals(method) || "DELETE".equals(method))
                && path.startsWith("/api/v1/") && !path.startsWith("/api/v1/auth/")
                && !AUTOMATIC_READ_STATE.matcher(path).matches();
    }

    private static boolean isProtected(HttpServletRequest request) {
        String path = path(request);
        if (path.equals("/ws")) return true;
        if (!path.startsWith("/api/v1/")) return false;
        if (!"GET".equals(request.getMethod())) {
            return !"POST".equals(request.getMethod()) || !PUBLIC_API_POSTS.contains(path);
        }
        return !path.equals("/api/v1/auth/csrf") && !path.equals("/api/v1/health")
                && !path.startsWith("/api/v1/properties")
                && !path.startsWith("/api/v1/property-categories")
                && !path.startsWith("/api/v1/property-subtypes")
                && !path.startsWith("/api/v1/amenities");
    }

    private static String path(HttpServletRequest request) {
        return request.getRequestURI().substring(request.getContextPath().length());
    }
}
