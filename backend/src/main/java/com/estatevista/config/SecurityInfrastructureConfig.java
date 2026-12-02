package com.estatevista.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.security.web.csrf.CsrfTokenRepository;

/**
 * Servlet security infrastructure that must exist even when the full HTTP
 * security filter chain is not installed.
 *
 * <p>The operator bootstrap/recovery mode runs with the web server disabled and
 * therefore skips {@link SecurityConfig}. Authentication controllers and their
 * isolated tests still require the session-backed security context and CSRF
 * token repositories, so these two non-authoritative beans are defined
 * independently of the servlet-guarded filter chain. No filter chain, matcher,
 * or login surface is created here.</p>
 */
@Configuration
public class SecurityInfrastructureConfig {

    @Bean
    public SecurityContextRepository securityContextRepository() {
        return new HttpSessionSecurityContextRepository();
    }

    @Bean
    public CsrfTokenRepository csrfTokenRepository() {
        return new SecureCsrfTokenRepository();
    }
}
