package com.estatevista.security;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import com.estatevista.common.exception.ErrorCode;
import com.estatevista.common.exception.RateLimitExceededException;
import com.estatevista.common.response.ApiErrorResponse;
import tools.jackson.databind.ObjectMapper;

import org.springframework.http.HttpMethod;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.util.matcher.OrRequestMatcher;
import org.springframework.security.web.util.matcher.RequestMatcher;
import org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Applies the approved Stage 4 property and Stage 6.2 favorites rate limits
 * from {@code SECURITY_ARCHITECTURE.md} §11.9.
 *
 * <p>Public surfaces are keyed by socket client address; client-supplied
 * forwarded headers are never trusted. Authenticated surfaces are keyed by the
 * server-side session principal, never by a request parameter. Favorite
 * mutations consume both the shared authenticated bucket and the approved
 * 60/minute favorite-mutation bucket in one atomic decision. Image uploads keep
 * their existing service-level 20/hour/user scope so one upload is counted
 * once. Rejections use the standard API envelope and {@code Retry-After}.</p>
 */
public final class PropertyRateLimitFilter extends OncePerRequestFilter {

    private static final RequestMatcher PUBLIC_SEARCH = new OrRequestMatcher(List.of(
            PathPatternRequestMatcher.pathPattern(HttpMethod.GET, "/api/v1/properties"),
            PathPatternRequestMatcher.pathPattern(HttpMethod.GET, "/api/v1/properties/recent"),
            PathPatternRequestMatcher.pathPattern(
                    HttpMethod.GET, "/api/v1/properties/{propertyId}/related"),
            PathPatternRequestMatcher.pathPattern(HttpMethod.GET, "/api/v1/property-categories"),
            PathPatternRequestMatcher.pathPattern(HttpMethod.GET, "/api/v1/property-subtypes"),
            PathPatternRequestMatcher.pathPattern(HttpMethod.GET, "/api/v1/amenities")));

    private static final RequestMatcher PROPERTY_DETAIL = new OrRequestMatcher(List.of(
            PathPatternRequestMatcher.pathPattern(HttpMethod.GET, "/api/v1/properties/{propertyId}"),
            PathPatternRequestMatcher.pathPattern(
                    HttpMethod.GET, "/api/v1/properties/{propertyId}/images")));

    private static final RequestMatcher IMAGE_UPLOAD = PathPatternRequestMatcher.pathPattern(
            HttpMethod.POST, "/api/v1/properties/{propertyId}/images");

    private static final RequestMatcher FAVORITE_MUTATION = new OrRequestMatcher(List.of(
            PathPatternRequestMatcher.pathPattern(
                    HttpMethod.POST, "/api/v1/favorites/{propertyId}"),
            PathPatternRequestMatcher.pathPattern(
                    HttpMethod.DELETE, "/api/v1/favorites/{propertyId}")));

    private static final RequestMatcher FAVORITE_READ = new OrRequestMatcher(List.of(
            PathPatternRequestMatcher.pathPattern(HttpMethod.GET, "/api/v1/favorites"),
            PathPatternRequestMatcher.pathPattern(HttpMethod.GET, "/api/v1/favorites/status"),
            PathPatternRequestMatcher.pathPattern(
                    HttpMethod.GET, "/api/v1/favorites/{propertyId}/status")));

    private static final RequestMatcher INQUIRY_SUBMISSION =
            PathPatternRequestMatcher.pathPattern(
                    HttpMethod.POST, "/api/v1/properties/{propertyId}/inquiries");

    private static final RequestMatcher INQUIRY_READ = new OrRequestMatcher(List.of(
            PathPatternRequestMatcher.pathPattern(HttpMethod.GET, "/api/v1/inquiries/me"),
            PathPatternRequestMatcher.pathPattern(HttpMethod.GET, "/api/v1/inquiries/{inquiryId}"),
            PathPatternRequestMatcher.pathPattern(HttpMethod.GET, "/api/v1/agents/me/inquiries"),
            PathPatternRequestMatcher.pathPattern(HttpMethod.GET, "/api/v1/admin/inquiries")));

    private static final RequestMatcher INQUIRY_STATUS_MUTATION =
            PathPatternRequestMatcher.pathPattern(
                    HttpMethod.PATCH, "/api/v1/inquiries/{inquiryId}/status");

    /** Stage 8.4 activation is a public, token-guessing-sensitive surface. */
    private static final RequestMatcher ACCOUNT_ACTIVATION =
            PathPatternRequestMatcher.pathPattern(
                    HttpMethod.POST, "/api/v1/auth/reset-password");

    /** Stage 8.4 privileged account mutations reuse the admin bucket. */
    private static final RequestMatcher ADMIN_USER_MUTATION = new OrRequestMatcher(List.of(
            PathPatternRequestMatcher.pathPattern(HttpMethod.POST, "/api/v1/admin/users"),
            PathPatternRequestMatcher.pathPattern(HttpMethod.POST, "/api/v1/admin/users/{userId}/activation"),
            PathPatternRequestMatcher.pathPattern(
                    HttpMethod.PATCH, "/api/v1/admin/users/{userId}"),
            PathPatternRequestMatcher.pathPattern(
                    HttpMethod.PATCH, "/api/v1/admin/users/{userId}/status"),
            PathPatternRequestMatcher.pathPattern(
                    HttpMethod.PATCH, "/api/v1/admin/users/{userId}/role"),
            PathPatternRequestMatcher.pathPattern(
                    HttpMethod.PATCH, "/api/v1/admin/users/{userId}/owner")));

    /** Stage 8.4 owner-scoped reads reuse the shared authenticated bucket. */
    private static final RequestMatcher ADMIN_USER_READ = new OrRequestMatcher(List.of(
            PathPatternRequestMatcher.pathPattern(HttpMethod.GET, "/api/v1/admin/users"),
            PathPatternRequestMatcher.pathPattern(
                    HttpMethod.GET, "/api/v1/admin/users/{userId}")));

    /** Stage 7.3 reuses the approved shared authenticated bucket; no new limit is invented. */
    private static final RequestMatcher CHAT_API = new OrRequestMatcher(List.of(
            PathPatternRequestMatcher.pathPattern(
                    HttpMethod.POST, "/api/v1/properties/{propertyId}/conversations"),
            PathPatternRequestMatcher.pathPattern(
                    HttpMethod.POST, "/api/v1/inquiries/{inquiryId}/conversation"),
            PathPatternRequestMatcher.pathPattern(HttpMethod.GET, "/api/v1/conversations"),
            PathPatternRequestMatcher.pathPattern(
                    HttpMethod.GET, "/api/v1/conversations/{conversationId}"),
            PathPatternRequestMatcher.pathPattern(
                    HttpMethod.GET, "/api/v1/conversations/{conversationId}/messages"),
            PathPatternRequestMatcher.pathPattern(
                    HttpMethod.PATCH, "/api/v1/conversations/{conversationId}/read-state")));

    /** Stage 8.2 dashboards reuse the shared authenticated read bucket. */
    private static final RequestMatcher DASHBOARD_READ = new OrRequestMatcher(List.of(
            PathPatternRequestMatcher.pathPattern(HttpMethod.GET, "/api/v1/dashboard/buyer"),
            PathPatternRequestMatcher.pathPattern(HttpMethod.GET, "/api/v1/dashboard/agent"),
            PathPatternRequestMatcher.pathPattern(HttpMethod.GET, "/api/v1/dashboard/admin")));

    /** Stage 8.3 notifications reuse the same shared authenticated bucket. */
    private static final RequestMatcher NOTIFICATION_API = new OrRequestMatcher(List.of(
            PathPatternRequestMatcher.pathPattern(HttpMethod.GET, "/api/v1/notifications"),
            PathPatternRequestMatcher.pathPattern(
                    HttpMethod.GET, "/api/v1/notifications/unread-count"),
            PathPatternRequestMatcher.pathPattern(HttpMethod.PATCH, "/api/v1/notifications/read-all"),
            PathPatternRequestMatcher.pathPattern(
                    HttpMethod.PATCH, "/api/v1/notifications/{notificationId}/read")));

    private static final RequestMatcher PROPERTY_MUTATION = new OrRequestMatcher(List.of(
            PathPatternRequestMatcher.pathPattern(HttpMethod.POST, "/api/v1/properties"),
            PathPatternRequestMatcher.pathPattern(HttpMethod.PATCH, "/api/v1/properties/{propertyId}"),
            PathPatternRequestMatcher.pathPattern(
                    HttpMethod.PATCH, "/api/v1/properties/{propertyId}/status"),
            PathPatternRequestMatcher.pathPattern(
                    HttpMethod.PATCH, "/api/v1/properties/{propertyId}/images/{imageId}"),
            PathPatternRequestMatcher.pathPattern(
                    HttpMethod.PATCH, "/api/v1/properties/{propertyId}/images/{imageId}/primary"),
            PathPatternRequestMatcher.pathPattern(
                    HttpMethod.PATCH, "/api/v1/admin/properties/{propertyId}/assignment"),
            PathPatternRequestMatcher.pathPattern(HttpMethod.PUT, "/api/v1/properties/{propertyId}"),
            PathPatternRequestMatcher.pathPattern(HttpMethod.DELETE, "/api/v1/properties/{propertyId}"),
            PathPatternRequestMatcher.pathPattern(
                    HttpMethod.DELETE, "/api/v1/properties/{propertyId}/images/{imageId}")));

    private final RateLimitService rateLimitService;
    private final ObjectMapper objectMapper;

    public PropertyRateLimitFilter(RateLimitService rateLimitService, ObjectMapper objectMapper) {
        this.rateLimitService = rateLimitService;
        this.objectMapper = objectMapper;
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain) throws ServletException, IOException {
        String scope = resolveScope(request);
        if (scope == null) {
            filterChain.doFilter(request, response);
            return;
        }

        try {
            if (ACCOUNT_ACTIVATION.matches(request)) {
                rateLimitService.acquire(scope, request.getRemoteAddr());
            } else if (ADMIN_USER_MUTATION.matches(request)) {
                rateLimitService.acquire(
                        List.of(RateLimitService.SCOPE_AUTHENTICATED_API, scope), resolveIdentity(request));
            } else if (FAVORITE_MUTATION.matches(request)) {
                rateLimitService.acquire(
                        List.of(RateLimitService.SCOPE_AUTHENTICATED_API,
                                RateLimitService.SCOPE_FAVORITE_MUTATION),
                        resolveIdentity(request));
            } else if (INQUIRY_SUBMISSION.matches(request)) {
                rateLimitService.acquire(
                        List.of(RateLimitService.SCOPE_AUTHENTICATED_API,
                                RateLimitService.SCOPE_INQUIRY_SUBMISSION_BURST,
                                RateLimitService.SCOPE_INQUIRY_SUBMISSION_SUSTAINED),
                        resolveIdentity(request));
            } else if (INQUIRY_STATUS_MUTATION.matches(request) && isAdmin()) {
                // ADMIN status mutations consume both approved buckets together;
                // buyer submission buckets never apply to status mutations.
                rateLimitService.acquire(
                        List.of(RateLimitService.SCOPE_AUTHENTICATED_API,
                                RateLimitService.SCOPE_ADMIN_MUTATION),
                        resolveIdentity(request));
            } else {
                rateLimitService.acquire(scope, resolveIdentity(request));
            }
        } catch (RateLimitExceededException exception) {
            writeRateLimitError(request, response, exception);
            return;
        }
        filterChain.doFilter(request, response);
    }

    private static String resolveScope(HttpServletRequest request) {
        if (IMAGE_UPLOAD.matches(request)) {
            return null;
        }
        if (ACCOUNT_ACTIVATION.matches(request)) {
            return RateLimitService.SCOPE_ACCOUNT_ACTIVATION;
        }
        if (ADMIN_USER_MUTATION.matches(request)) {
            return RateLimitService.SCOPE_ADMIN_MUTATION;
        }
        if (ADMIN_USER_READ.matches(request)) {
            return RateLimitService.SCOPE_AUTHENTICATED_API;
        }
        if (FAVORITE_MUTATION.matches(request) || FAVORITE_READ.matches(request)) {
            return RateLimitService.SCOPE_AUTHENTICATED_API;
        }
        if (INQUIRY_SUBMISSION.matches(request)
                || INQUIRY_READ.matches(request)
                || INQUIRY_STATUS_MUTATION.matches(request)
                || CHAT_API.matches(request)
                || DASHBOARD_READ.matches(request)
                || NOTIFICATION_API.matches(request)) {
            return RateLimitService.SCOPE_AUTHENTICATED_API;
        }
        if (PUBLIC_SEARCH.matches(request)) {
            return RateLimitService.SCOPE_PUBLIC_SEARCH;
        }
        if (PROPERTY_DETAIL.matches(request)) {
            return RateLimitService.SCOPE_PROPERTY_DETAIL;
        }
        if (PROPERTY_MUTATION.matches(request)) {
            return isAdmin() ? RateLimitService.SCOPE_ADMIN_MUTATION
                    : RateLimitService.SCOPE_AUTHENTICATED_API;
        }
        return null;
    }

    private static String resolveIdentity(HttpServletRequest request) {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication != null && authentication.isAuthenticated()
                && authentication.getPrincipal() != null) {
            String principal = authentication.getName();
            if (principal != null && !"anonymousUser".equals(principal)) {
                return "user:" + principal;
            }
        }
        String address = request.getRemoteAddr();
        return "ip:" + (address == null || address.isBlank() ? "unknown" : address);
    }

    private static boolean isAdmin() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !authentication.isAuthenticated()) {
            return false;
        }
        for (GrantedAuthority authority : authentication.getAuthorities()) {
            if ("ROLE_ADMIN".equals(authority.getAuthority())) {
                return true;
            }
        }
        return false;
    }

    private void writeRateLimitError(
            HttpServletRequest request,
            HttpServletResponse response,
            RateLimitExceededException exception) throws IOException {
        response.setStatus(ErrorCode.TOO_MANY_REQUESTS.status().value());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        response.setHeader(HttpHeaders.CACHE_CONTROL, "no-store");
        response.setHeader(
                "Retry-After", String.valueOf(exception.getRetryAfterSeconds()));
        objectMapper.writeValue(
                response.getOutputStream(),
                ApiErrorResponse.of(
                        ErrorCode.TOO_MANY_REQUESTS,
                        exception.getMessage(),
                        List.of(),
                        request.getRequestURI()));
    }
}
