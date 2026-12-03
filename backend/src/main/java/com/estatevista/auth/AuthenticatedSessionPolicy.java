package com.estatevista.auth;

import java.time.Duration;

import com.estatevista.authorization.PlatformRole;
import com.estatevista.authorization.SessionAuthenticationToken;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/** JDBC clocks owned by the authenticated session policy. All cutoff checks use database time. */
@Component
@ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
public class AuthenticatedSessionPolicy {

    public static final int MAX_SESSIONS = 5;
    public static final Duration ABSOLUTE = Duration.ofHours(12);

    private static final String CLOCK = """
            with instant as (select floor(extract(epoch from clock_timestamp()) * 1000)::bigint as now_ms)
            """;
    private static final String VALID = """
            session_id = ? and principal_name = ? and creation_time = ?
            and last_access_time >= creation_time and last_access_time <= instant.now_ms
            and max_inactive_interval = ?
            and expiry_time > instant.now_ms
            and least(creation_time + ?, last_access_time + max_inactive_interval * 1000::bigint) > instant.now_ms
            """;

    private final JdbcTemplate jdbc;

    public AuthenticatedSessionPolicy(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public static Duration idle(PlatformRole role) {
        return Duration.ofMinutes(role == PlatformRole.ADMIN ? 15 : 30);
    }

    public boolean valid(String id, SessionAuthenticationToken token, PlatformRole role) {
        return check(id, token, role, false);
    }

    /** Lock the admitted session in the caller's chat transaction until persistence completes. */
    public boolean lockForChat(String id, SessionAuthenticationToken token, PlatformRole role) {
        return check(id, token, role, true);
    }

    private boolean check(String id, SessionAuthenticationToken token, PlatformRole role, boolean lock) {
        if (id == null || token.authenticatedAtMillis() <= 0) return false;
        if (lock) {
            // A lock wait must not reuse a timestamp read before the wait.
            boolean exists = !jdbc.queryForList("""
                    select 1 from spring_session where session_id = ? and principal_name = ?
                    for share
                    """, Integer.class, id, token.getName()).isEmpty();
            if (!exists) return false;
        }
        return !jdbc.queryForList(CLOCK + """
                select 1 from spring_session cross join instant where
                """ + VALID, Integer.class, id, token.getName(), token.authenticatedAtMillis(),
                idle(role).toSeconds(), ABSOLUTE.toMillis()).isEmpty();
    }

    public void touch(String id, SessionAuthenticationToken token, PlatformRole role) {
        if (id == null || token.authenticatedAtMillis() <= 0) return;
        // Repeat the cutoff against the live clock after any conflicting row update.
        jdbc.update(CLOCK + """
                update spring_session set
                    last_access_time = greatest(last_access_time, instant.now_ms),
                    expiry_time = least(creation_time + ?, greatest(last_access_time, instant.now_ms)
                                        + max_inactive_interval * 1000::bigint)
                from instant where
                """ + VALID + """
                and least(expiry_time, creation_time + ?, last_access_time + max_inactive_interval * 1000::bigint)
                    > floor(extract(epoch from clock_timestamp()) * 1000)::bigint
                """, ABSOLUTE.toMillis(), id, token.getName(), token.authenticatedAtMillis(),
                idle(role).toSeconds(), ABSOLUTE.toMillis(), ABSOLUTE.toMillis());
    }
}
