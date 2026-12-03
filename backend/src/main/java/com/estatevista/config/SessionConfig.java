package com.estatevista.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.session.config.SessionRepositoryCustomizer;
import org.springframework.session.jdbc.JdbcIndexedSessionRepository;
import org.springframework.session.web.http.CookieHttpSessionIdResolver;
import org.springframework.session.web.http.HttpSessionIdResolver;
import org.springframework.session.web.http.CookieSerializer;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionOperations;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.session.web.http.DefaultCookieSerializer;

/**
 * Aligns Spring Session's cookie with the documented servlet session cookie
 * policy so JDBC-backed sessions use the approved name and attributes.
 */
@ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
@Configuration
public class SessionConfig {

    @Bean
    public HttpSessionIdResolver httpSessionIdResolver(CookieSerializer serializer) {
        var resolver = new CookieHttpSessionIdResolver();
        resolver.setCookieSerializer(serializer);
        return resolver;
    }

    @Bean
    public TransactionOperations springSessionTransactionOperations(PlatformTransactionManager manager) {
        return new TransactionTemplate(manager);
    }

    @Bean
    public SessionRepositoryCustomizer<JdbcIndexedSessionRepository> authenticatedSessionClocks() {
        return repository -> {
            // Match the framework's parameter order, but only its anonymous rows
            // may slide automatically when SessionRepositoryFilter commits.
            repository.setUpdateSessionQuery("""
                    update %TABLE_NAME% set
                    session_id = case when principal_name is null then ? else session_id end,
                    last_access_time = case when principal_name is null then ? else last_access_time end,
                    max_inactive_interval = case when principal_name is null then ? else max_inactive_interval end,
                    expiry_time = case when principal_name is null then ? else expiry_time end,
                    principal_name = coalesce(principal_name, cast(? as varchar))
                    where primary_id = ?
                    """);
            repository.setDeleteSessionsByExpiryTimeQuery("""
                    delete from %TABLE_NAME% where primary_id in (
                        select primary_id from %TABLE_NAME% where expiry_time <= ?
                        order by expiry_time limit 500 for update skip locked
                    )
                    """);
        };
    }

    @Bean
    public CookieSerializer cookieSerializer(
            @Value("${server.servlet.session.cookie.name:EV_SESSION}") String cookieName,
            @Value("${server.servlet.session.cookie.secure:false}") boolean secure,
            @Value("${server.servlet.session.cookie.same-site:lax}") String sameSite) {
        DefaultCookieSerializer serializer = new DefaultCookieSerializer();
        serializer.setCookieName(cookieName);
        serializer.setCookiePath("/");
        serializer.setUseHttpOnlyCookie(true);
        serializer.setUseSecureCookie(secure);
        serializer.setSameSite(sameSite);
        return serializer;
    }
}
