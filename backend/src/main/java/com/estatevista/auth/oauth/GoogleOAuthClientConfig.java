package com.estatevista.auth.oauth;

import java.io.IOException;
import java.util.List;

import com.estatevista.audit.AuditEventService;
import com.estatevista.common.exception.RateLimitExceededException;
import com.estatevista.config.PublicRequestPaths;
import com.estatevista.security.RateLimitService;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.ObjectPostProcessor;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.client.OAuth2AuthorizedClient;
import org.springframework.security.oauth2.client.registration.ClientRegistration;
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository;
import org.springframework.security.oauth2.client.registration.InMemoryClientRegistrationRepository;
import org.springframework.security.oauth2.client.web.OAuth2AuthorizedClientRepository;
import org.springframework.security.oauth2.client.web.OAuth2LoginAuthenticationFilter;
import org.springframework.security.oauth2.core.AuthorizationGrantType;
import org.springframework.security.oauth2.core.ClientAuthenticationMethod;
import org.springframework.security.oauth2.core.oidc.IdTokenClaimNames;
import org.springframework.security.web.authentication.session.NullAuthenticatedSessionStrategy;
import org.springframework.security.web.context.NullSecurityContextRepository;
import org.springframework.web.filter.OncePerRequestFilter;

@Configuration
public class GoogleOAuthClientConfig {

    public static void configure(HttpSecurity http, ClientRegistrationRepository registrations,
            GoogleAuthProperties properties, List<String> allowedOrigins, GoogleOAuthSuccessHandler success,
            GoogleOAuthFailureHandler failure, RateLimitService limiter, AuditEventService audit) throws Exception {
        var requests = new GoogleOAuthAuthorizationRequests(allowedOrigins, properties);
        http.oauth2Login(oauth -> oauth.clientRegistrationRepository(registrations)
                .loginPage("/login.html")
                .loginProcessingUrl(GoogleOAuthConstants.CALLBACK_PATH)
                .authorizationEndpoint(endpoint -> endpoint.authorizationRequestRepository(requests))
                .authorizedClientRepository(new DiscardingAuthorizedClients())
                .successHandler(success)
                .failureHandler(failure)
                .withObjectPostProcessor(new ObjectPostProcessor<OAuth2LoginAuthenticationFilter>() {
                    @Override
                    public <O extends OAuth2LoginAuthenticationFilter> O postProcess(O filter) {
                        // The verified local account is the only authentication written to Spring Session.
                        filter.setSecurityContextRepository(new NullSecurityContextRepository());
                        filter.setSessionAuthenticationStrategy(new NullAuthenticatedSessionStrategy());
                        return filter;
                    }
                }));
        http.addFilterBefore(new OncePerRequestFilter() {
            @Override
            protected boolean shouldNotFilter(HttpServletRequest request) {
                return !GoogleOAuthConstants.CALLBACK_PATH.equals(PublicRequestPaths.pathWithinApplication(request));
            }

            @Override
            protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
                    throws ServletException, IOException {
                response.setHeader("Referrer-Policy", "no-referrer");
                response.setHeader("Cache-Control", "no-store");
                if (!"GET".equals(request.getMethod())) {
                    response.setStatus(HttpServletResponse.SC_METHOD_NOT_ALLOWED);
                    return;
                }
                try {
                    limiter.acquire(RateLimitService.SCOPE_LOGIN, "google-callback|" + request.getRemoteAddr());
                } catch (RateLimitExceededException exception) {
                    audit.recordGoogleOAuth(AuditEventService.GoogleOAuthOutcome.CALLBACK_RATE_LIMITED, null, request);
                    response.setHeader("Retry-After", Long.toString(exception.getRetryAfterSeconds()));
                    response.setStatus(429);
                    return;
                }
                chain.doFilter(request, response);
            }
        }, OAuth2LoginAuthenticationFilter.class);
    }

    private static final class DiscardingAuthorizedClients implements OAuth2AuthorizedClientRepository {
        @Override
        public <T extends OAuth2AuthorizedClient> T loadAuthorizedClient(String registrationId,
                Authentication principal, HttpServletRequest request) {
            return null;
        }

        @Override
        public void saveAuthorizedClient(OAuth2AuthorizedClient client, Authentication principal,
                HttpServletRequest request, HttpServletResponse response) {
        }

        @Override
        public void removeAuthorizedClient(String registrationId, Authentication principal,
                HttpServletRequest request, HttpServletResponse response) {
        }
    }

    @Bean
    @ConditionalOnProperty(prefix = "app.auth.google", name = "enabled", havingValue = "true")
    public ClientRegistrationRepository googleClientRegistrationRepository(GoogleAuthProperties properties) {
        List<String> problems = properties.configurationProblems();
        if (!problems.isEmpty()) {
            throw new IllegalStateException("Google authentication is enabled but misconfigured: " + String.join("; ", problems));
        }
        ClientRegistration registration = ClientRegistration.withRegistrationId(GoogleOAuthConstants.REGISTRATION_ID)
                .clientId(properties.clientId().trim())
                .clientSecret(properties.clientSecret().trim())
                .clientAuthenticationMethod(ClientAuthenticationMethod.CLIENT_SECRET_BASIC)
                .authorizationGrantType(AuthorizationGrantType.AUTHORIZATION_CODE)
                .redirectUri((properties.hasPublicBaseUrl() ? properties.publicBaseUrl() : "{baseUrl}")
                        + GoogleOAuthConstants.CALLBACK_PATH)
                .clientSettings(ClientRegistration.ClientSettings.builder().requireProofKey(true).build())
                .scope("openid", "profile", "email")
                .authorizationUri("https://accounts.google.com/o/oauth2/v2/auth")
                .tokenUri("https://oauth2.googleapis.com/token")
                .jwkSetUri("https://www.googleapis.com/oauth2/v3/certs")
                .issuerUri("https://accounts.google.com")
                .userInfoUri("https://openidconnect.googleapis.com/v1/userinfo")
                .userNameAttributeName(IdTokenClaimNames.SUB)
                .clientName("Google")
                .build();
        return new InMemoryClientRegistrationRepository(registration);
    }
}
