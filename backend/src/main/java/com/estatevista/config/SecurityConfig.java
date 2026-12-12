package com.estatevista.config;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import com.estatevista.audit.AuditEventService;
import com.estatevista.auth.AuthenticatedSessionPolicy;
import com.estatevista.websocket.WebSocketSessionRevocationService;
import com.estatevista.authorization.AccountAuthorizationService;
import com.estatevista.authorization.SessionAuthorizationFilter;
import com.estatevista.common.exception.ErrorCode;
import com.estatevista.common.response.ApiErrorResponse;
import com.estatevista.security.PropertyRateLimitFilter;
import com.estatevista.security.RateLimitService;
import com.estatevista.auth.oauth.GoogleOAuthFailureHandler;
import com.estatevista.auth.oauth.GoogleOAuthSuccessHandler;
import com.estatevista.auth.oauth.GoogleAuthProperties;
import com.estatevista.auth.oauth.GoogleOAuthClientConfig;
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository;
import tools.jackson.databind.ObjectMapper;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.access.AccessDeniedHandler;
import org.springframework.security.web.access.intercept.AuthorizationFilter;
import org.springframework.security.web.context.SecurityContextHolderFilter;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.security.web.csrf.CsrfException;
import org.springframework.security.web.csrf.CsrfFilter;
import org.springframework.security.web.csrf.CsrfTokenRepository;
import org.springframework.security.web.csrf.CsrfTokenRequestAttributeHandler;
import org.springframework.security.web.header.writers.ReferrerPolicyHeaderWriter.ReferrerPolicy;
import org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher;
import org.springframework.security.web.util.matcher.RequestMatcher;
import org.springframework.web.filter.CorsFilter;

/**
 * Security filter chain.
 *
 * <p>The chain is deny-by-default. Stage 3.4 adds session-based authentication
 * endpoints: CSRF bootstrap and login are publicly reachable (login remains CSRF
 * protected), the authenticated principal can be inspected at {@code /auth/me},
 * and logout invalidates the server-side session. Registration remains
 * CSRF-exempt with exact Origin/Referer validation. Stage 3.5 requires an
 * authenticated session for the WebSocket handshake and restricts the management
 * path prefixes by role. Everything not explicitly allowlisted stays denied,
 * including non-health Actuator endpoints and non-GET health probes. Stage 3.6
 * corrective audit coverage records CSRF failures and authorization denials in
 * this handler without changing the generic error response.</p>
 */
@Configuration
@org.springframework.context.annotation.Import(SecurityInfrastructureConfig.class)
@EnableWebSecurity
@ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
public class SecurityConfig {

    private final ObjectMapper objectMapper;
    private final AppProperties appProperties;
    private final ObjectProvider<AccountAuthorizationService> accountAuthorizationService;
    private final ObjectProvider<AuditEventService> auditEventService;
    private final ObjectProvider<RateLimitService> rateLimitService;
    private final ObjectProvider<GoogleOAuthSuccessHandler> googleOAuthSuccessHandler;
    private final ObjectProvider<GoogleOAuthFailureHandler> googleOAuthFailureHandler;
    private final ObjectProvider<ClientRegistrationRepository> clientRegistrationRepository;

    public SecurityConfig(
            ObjectMapper objectMapper,
            AppProperties appProperties,
            ObjectProvider<AccountAuthorizationService> accountAuthorizationService,
            ObjectProvider<AuditEventService> auditEventService,
            ObjectProvider<RateLimitService> rateLimitService,
            ObjectProvider<GoogleOAuthSuccessHandler> googleOAuthSuccessHandler,
            ObjectProvider<GoogleOAuthFailureHandler> googleOAuthFailureHandler,
            ObjectProvider<ClientRegistrationRepository> clientRegistrationRepository) {
        this.objectMapper = objectMapper;
        this.appProperties = appProperties;
        this.accountAuthorizationService = accountAuthorizationService;
        this.auditEventService = auditEventService;
        this.rateLimitService = rateLimitService;
        this.googleOAuthSuccessHandler = googleOAuthSuccessHandler;
        this.googleOAuthFailureHandler = googleOAuthFailureHandler;
        this.clientRegistrationRepository = clientRegistrationRepository;
    }

    @Bean
    public SecurityFilterChain securityFilterChain(
            HttpSecurity http,
            SecurityContextRepository securityContextRepository,
            CsrfTokenRepository csrfTokenRepository,
            ObjectProvider<AuthenticatedSessionPolicy> sessionPolicy,
            ObjectProvider<WebSocketSessionRevocationService> sessionRevocation,
            ObjectProvider<GoogleAuthProperties> googleProperties) throws Exception {
        AuthenticationEntryPoint authenticationEntryPoint = (request, response, exception) ->
                writeJsonError(request, response, ErrorCode.UNAUTHORIZED, null);
        AccessDeniedHandler accessDeniedHandler = (request, response, exception) -> {
            AuditEventService audit = auditEventService.getIfAvailable();
            if (audit != null) {
                if (exception instanceof CsrfException) {
                    audit.recordCsrfFailure(request);
                } else {
                    audit.recordAccessDenied(request);
                }
            }
            writeJsonError(request, response, ErrorCode.FORBIDDEN, null);
        };

        PathPatternRequestMatcher registrationPost = PathPatternRequestMatcher.pathPattern(
                HttpMethod.POST, "/api/v1/auth/register");
        PathPatternRequestMatcher activationPost = PathPatternRequestMatcher.pathPattern(
                HttpMethod.POST, "/api/v1/auth/reset-password");

        List<String> allowedOrigins = AllowedOrigins.requireExplicit(
                appProperties.cors().allowedOrigins(), "app.cors.allowed-origins");
        RequestMatcher stateChangingApiRequest = request -> {
            String uri = request.getRequestURI();
            String contextPath = request.getContextPath();
            String path = uri.startsWith(contextPath) ? uri.substring(contextPath.length()) : uri;
            return path.startsWith("/api/");
        };
        // Only unknown public HTML documents fall through to the branded 404
        // page. API, Actuator, WebSocket, error and static-asset paths keep the
        // explicit matchers declared below.
        RequestMatcher publicDocumentGet = PublicRequestPaths::isPublicDocumentGet;
        AuthOriginValidationFilter originFilter = new AuthOriginValidationFilter(
                allowedOrigins, objectMapper, stateChangingApiRequest, auditEventService);

        CsrfTokenRequestAttributeHandler csrfRequestHandler = new CsrfTokenRequestAttributeHandler();
        csrfRequestHandler.setCsrfRequestAttributeName(null);

        http
                .cors(Customizer.withDefaults())
                .csrf(csrf -> csrf
                        .csrfTokenRepository(csrfTokenRepository)
                        .csrfTokenRequestHandler(csrfRequestHandler)
                        .ignoringRequestMatchers(registrationPost))
                .headers(headers -> headers
                        // FA-001: the approved media topology delivers property
                        // photographs from Cloudinary. Only that exact HTTPS host
                        // is added as an image source; no wildcard or unrelated
                        // directive is relaxed.
                        // Stage 4.2: MapLibre GL JS is vendored same-origin; the worker
                        // is loaded from the same origin. OpenFreeMap public tile/style/
                        // glyph/sprite/TileJSON resources are fetched from the single
                        // explicit provider origin. data:/blob: image sources support
                        // MapLibre canvas/sprite rendering. No remote scripts, no
                        // unsafe-eval, no wildcard origins, and no credentials are sent.
                        .contentSecurityPolicy(csp -> csp.policyDirectives(
                                "default-src 'self'; base-uri 'self'; object-src 'none'; "
                                        + "script-src 'self'; style-src 'self'; "
                                        + "worker-src 'self'; child-src 'self'; "
                                        + "img-src 'self' data: blob: https://res.cloudinary.com https://tiles.openfreemap.org; "
                                        + "connect-src 'self' https://tiles.openfreemap.org; "
                                        + "font-src 'self' data: https://tiles.openfreemap.org; "
                                        + "frame-ancestors 'none'; form-action 'self'"))
                        .httpStrictTransportSecurity(hsts -> hsts
                                .includeSubDomains(true)
                                .maxAgeInSeconds(31536000L))
                        .frameOptions(frame -> frame.deny())
                        .referrerPolicy(referrer -> referrer.policy(ReferrerPolicy.NO_REFERRER))
                        .permissionsPolicyHeader(policy -> policy.policy(
                                "camera=(), microphone=(), geolocation=(self)")))
                .authorizeHttpRequests(authorize -> authorize
                        .requestMatchers(registrationPost).permitAll()
                        .requestMatchers(activationPost).permitAll()
                        .requestMatchers(HttpMethod.POST, "/api/v1/auth/activation/resend",
                                "/api/v1/auth/activation/confirm", "/api/v1/auth/recovery/request",
                                "/api/v1/auth/recovery/complete", "/api/v1/contact").permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/v1/auth/csrf").permitAll()
                        .requestMatchers(HttpMethod.POST, "/api/v1/auth/login").permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/v1/auth/oauth/google/status").permitAll()
                        .requestMatchers(HttpMethod.POST, "/api/v1/auth/oauth/google/link/start").authenticated()
                        .requestMatchers("/oauth2/authorization/**", "/login/oauth2/code/**").permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/v1/auth/me").authenticated()
                        .requestMatchers(HttpMethod.POST, "/api/v1/auth/logout").authenticated()
                        .requestMatchers(HttpMethod.GET, "/api/v1/users/me").authenticated()
                        .requestMatchers(HttpMethod.PATCH, "/api/v1/users/me").authenticated()
                        // Stage 8.2 dashboards: exact role gates are declared before
                        // broader prefixes. Any other dashboard path stays denied.
                        .requestMatchers(HttpMethod.GET, "/api/v1/dashboard/buyer").hasRole("BUYER")
                        .requestMatchers(HttpMethod.GET, "/api/v1/dashboard/agent").hasRole("AGENT")
                        .requestMatchers(HttpMethod.GET, "/api/v1/dashboard/admin").hasRole("ADMIN")
                        .requestMatchers("/api/v1/dashboard/**").denyAll()
                        // Stage 8.3 notifications: exact recipient-owned routes are
                        // declared before the deny-all prefix. Literal routes precede
                        // the variable notification-ID route.
                        .requestMatchers(HttpMethod.GET,
                                "/api/v1/notifications",
                                "/api/v1/notifications/unread-count").authenticated()
                        .requestMatchers(HttpMethod.PATCH,
                                "/api/v1/notifications/read-all",
                                "/api/v1/notifications/{notificationId}/read").authenticated()
                        .requestMatchers("/api/v1/notifications",
                                "/api/v1/notifications/**").denyAll()
                        // Stage 6.2 favorites: explicit BUYER-only surfaces. The
                        // literal batch status route precedes the variable one.
                        .requestMatchers(HttpMethod.GET, "/api/v1/favorites").hasRole("BUYER")
                        .requestMatchers(HttpMethod.GET, "/api/v1/favorites/status")
                                .hasRole("BUYER")
                        .requestMatchers(HttpMethod.GET, "/api/v1/favorites/{propertyId}/status")
                                .hasRole("BUYER")
                        .requestMatchers(
                                HttpMethod.POST, "/api/v1/favorites/{propertyId}")
                                .hasRole("BUYER")
                        .requestMatchers(
                                HttpMethod.DELETE, "/api/v1/favorites/{propertyId}")
                                .hasRole("BUYER")
                        // Stage 6.4 inquiries: explicit routes only. Buyer history is
                        // listed before the variable detail route to avoid ambiguity.
                        .requestMatchers(
                                HttpMethod.POST, "/api/v1/properties/{propertyId}/inquiries")
                                .hasRole("BUYER")
                        .requestMatchers(HttpMethod.POST, "/api/v1/inquiries/{inquiryId}/conversation")
                                .hasRole("AGENT")
                        .requestMatchers(HttpMethod.GET, "/api/v1/inquiries/me")
                                .hasRole("BUYER")
                        .requestMatchers(HttpMethod.GET, "/api/v1/inquiries/{inquiryId}")
                                .hasAnyRole("BUYER", "AGENT", "ADMIN")
                        // Stage 7.3: private chat is participant-only. Exact routes
                        // are declared so ADMIN receives deny-by-default and the
                        // deferred status route cannot be matched by a variable.
                        .requestMatchers(HttpMethod.POST,
                                "/api/v1/properties/{propertyId}/conversations")
                                .hasRole("BUYER")
                        .requestMatchers(
                                HttpMethod.GET,
                                "/api/v1/conversations",
                                "/api/v1/conversations/{conversationId}",
                                "/api/v1/conversations/{conversationId}/messages")
                                .hasAnyRole("BUYER", "AGENT")
                        .requestMatchers(HttpMethod.PATCH,
                                "/api/v1/conversations/{conversationId}/read-state")
                                .hasAnyRole("BUYER", "AGENT")
                        // Stage 6.5: explicit management routes. Literal agent/admin
                        // inquiry paths are declared before the broader prefixes.
                        .requestMatchers(
                                HttpMethod.PATCH, "/api/v1/inquiries/{inquiryId}/status")
                                .hasAnyRole("AGENT", "ADMIN")
                        .requestMatchers(HttpMethod.GET, "/api/v1/agents/me/inquiries")
                                .hasRole("AGENT")
                        .requestMatchers(HttpMethod.GET, "/api/v1/admin/inquiries")
                                .hasRole("ADMIN")
                        .requestMatchers(HttpMethod.GET, appProperties.websocket().endpoint()).authenticated()
                        // Stage 8.4 privileged account management: exact ADMIN
                        // routes precede the broader admin prefix. The service
                        // layer independently revalidates PLATFORM_OWNER.
                        .requestMatchers(HttpMethod.GET,
                                "/api/v1/admin/users",
                                "/api/v1/admin/users/{userId}").hasRole("ADMIN")
                        .requestMatchers(HttpMethod.POST, "/api/v1/admin/users",
                                "/api/v1/admin/users/{userId}/activation").hasRole("ADMIN")
                        .requestMatchers(HttpMethod.PATCH,
                                "/api/v1/admin/users/{userId}",
                                "/api/v1/admin/users/{userId}/status",
                                "/api/v1/admin/users/{userId}/role",
                                "/api/v1/admin/users/{userId}/owner").hasRole("ADMIN")
                        .requestMatchers("/api/v1/admin/users", "/api/v1/admin/users/**").denyAll()
                        // Stage 4.3: method-specific assignment route must be
                        // evaluated before the broader admin prefix matcher.
                        .requestMatchers(HttpMethod.PATCH,
                                "/api/v1/admin/properties/{propertyId}/assignment").hasRole("ADMIN")
                        .requestMatchers("/api/v1/admin/**").hasRole("ADMIN")
                        .requestMatchers("/api/v1/agents/me/**").hasRole("AGENT")
                        .requestMatchers(HttpMethod.GET, "/api/v1/agents/{agentId}",
                                "/api/v1/agents/{agentId}/properties").permitAll()
                        .requestMatchers(HttpMethod.POST, "/api/v1/properties/{propertyId}/visits",
                                "/api/v1/properties/{propertyId}/reports").hasRole("BUYER")
                        .requestMatchers(HttpMethod.GET, "/api/v1/visits", "/api/v1/visits/{id}").authenticated()
                        .requestMatchers(HttpMethod.PATCH, "/api/v1/visits/{id}").authenticated()
                        .requestMatchers(HttpMethod.GET, "/api/v1/reports", "/api/v1/reports/{id}").hasRole("BUYER")
                        // Stage 4.2: explicit property routes. Unlisted property
                        // subpaths remain denied by anyRequest().denyAll().
                        .requestMatchers(HttpMethod.POST, "/api/v1/properties").hasRole("ADMIN")
                        // Deferred routes must not be mistaken for a UUID path variable.
                        .requestMatchers(HttpMethod.GET, "/api/v1/properties/featured").denyAll()
                        .requestMatchers(HttpMethod.GET,
                                "/api/v1/properties",
                                "/api/v1/properties/recent",
                                "/api/v1/properties/{propertyId}",
                                "/api/v1/properties/{propertyId}/related").permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/v1/admin/properties").hasRole("ADMIN")
                        .requestMatchers(HttpMethod.GET, "/api/v1/agents/me/properties").hasRole("AGENT")
                        .requestMatchers(HttpMethod.PATCH,
                                "/api/v1/properties/{propertyId}/status").authenticated()
                        .requestMatchers(HttpMethod.PATCH, "/api/v1/properties/{propertyId}").authenticated()
                        .requestMatchers(HttpMethod.PUT, "/api/v1/properties/{propertyId}").authenticated()
                        .requestMatchers(HttpMethod.DELETE, "/api/v1/properties/{propertyId}").hasRole("ADMIN")
                        // Stage 4.5: image metadata reads are public only for
                        // published properties; mutations require a session and
                        // are authorized again in the service layer.
                        .requestMatchers(HttpMethod.GET,
                                "/api/v1/properties/{propertyId}/images").permitAll()
                        .requestMatchers(HttpMethod.POST,
                                "/api/v1/properties/{propertyId}/images").authenticated()
                        .requestMatchers(HttpMethod.PATCH,
                                "/api/v1/properties/{propertyId}/images/{imageId}",
                                "/api/v1/properties/{propertyId}/images/{imageId}/primary")
                                .authenticated()
                        .requestMatchers(HttpMethod.DELETE,
                                "/api/v1/properties/{propertyId}/images/{imageId}")
                                .authenticated()
                        // Stage 4.4: public, read-only reference-data lookups.
                        .requestMatchers(HttpMethod.GET,
                                "/api/v1/property-categories",
                                "/api/v1/property-subtypes",
                                "/api/v1/amenities").permitAll()
                        .requestMatchers(HttpMethod.GET,
                                "/api/v1/health",
                                "/actuator/health",
                                "/actuator/health/readiness",
                                "/actuator/health/liveness").permitAll()
                        // Stage 9.3 single-origin deployment: the approved topology
                        // serves the packaged static frontend from this same origin.
                        // Public page routes and static assets are reachable without
                        // a session; dashboard routes are client-side gated by the
                        // authenticated frontend session lifecycle and every private
                        // API surface stays behind its own explicit policy above.
                        // The patterns never match /api/, /actuator/, /ws or /error.
                        .requestMatchers(HttpMethod.GET, "/",
                                "/index.html",
                                "/about.html",
                                "/account-email.html",
                                "/activate.html",
                                "/contact.html",
                                "/favorites.html",
                                "/login.html",
                                "/properties.html",
                                "/property-details.html",
                                "/compare.html",
                                "/agent-profile.html",
                                "/register.html",
                                "/404.html").permitAll()
                        .requestMatchers(HttpMethod.GET, "/dashboard/**").permitAll()
                        .requestMatchers(HttpMethod.GET,
                                "/assets/**",
                                "/css/**",
                                "/js/**",
                                "/images/**",
                                "/vendor/**").permitAll()
                        .requestMatchers("/error").permitAll()
                        // FA-002: an unknown public document route is allowed
                        // to reach MVC so the branded 404 page is rendered with
                        // HTTP 404. The classifier never matches /api, /actuator,
                        // /ws or /error, and every non-GET request stays denied.
                        .requestMatchers(publicDocumentGet).permitAll()
                        .anyRequest().denyAll())
                .securityContext(context -> context.securityContextRepository(securityContextRepository));

        // The resolver is absent only in isolated web-slice tests that import
        // this filter chain without persistence. Full application contexts
        // always install it and therefore re-verify session authorities.
        AccountAuthorizationService resolver = accountAuthorizationService.getIfAvailable();
        if (resolver != null) {
            http.addFilterAfter(
                    new SessionAuthorizationFilter(resolver, securityContextRepository, sessionPolicy.getIfAvailable(),
                            authenticationEntryPoint, sessionRevocation.getIfAvailable()),
                    SecurityContextHolderFilter.class);
        }

        RateLimitService limiter = rateLimitService.getIfAvailable();
        if (limiter != null) {
            http.addFilterBefore(
                    new PropertyRateLimitFilter(limiter, objectMapper),
                    AuthorizationFilter.class);
        }

        var registrations = clientRegistrationRepository.getIfAvailable();
        if (registrations != null) {
            GoogleOAuthClientConfig.configure(http, registrations, googleProperties.getObject(), allowedOrigins,
                    googleOAuthSuccessHandler.getObject(), googleOAuthFailureHandler.getObject(),
                    rateLimitService.getObject(), auditEventService.getObject());
        }

        http
                .sessionManagement(session -> session
                        .sessionCreationPolicy(SessionCreationPolicy.IF_REQUIRED)
                        .sessionFixation().migrateSession())
                .formLogin(AbstractHttpConfigurer::disable)
                .httpBasic(AbstractHttpConfigurer::disable)
                .logout(AbstractHttpConfigurer::disable)
                .addFilterBefore(originFilter, CorsFilter.class)
                .addFilterAfter(new PrivateResponseNoStoreFilter(), CorsFilter.class)
                .exceptionHandling(exceptions -> exceptions
                        .authenticationEntryPoint(authenticationEntryPoint)
                        .accessDeniedHandler(accessDeniedHandler));
        return http.build();
    }

    private void writeJsonError(
            HttpServletRequest request,
            HttpServletResponse response,
            ErrorCode errorCode,
            String message) throws IOException {
        response.setStatus(errorCode.status().value());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        response.setHeader(HttpHeaders.CACHE_CONTROL, "no-store");
        objectMapper.writeValue(
                response.getOutputStream(),
                ApiErrorResponse.of(
                        errorCode,
                        message,
                        List.of(),
                        request.getRequestURI()));
    }
}
