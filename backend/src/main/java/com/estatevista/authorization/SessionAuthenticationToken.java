package com.estatevista.authorization;

import java.util.Collection;

import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.GrantedAuthority;

/**
 * Authentication created by login and stored in the server-side session.
 *
 * <p>The marker type lets the request filter distinguish real session
 * authentications from test/dummy {@code Authentication} objects. Only marked
 * authentications are re-verified against the database on each request, so a
 * role change or account deactivation cannot leave stale privileges in an
 * existing session.</p>
 */
public final class SessionAuthenticationToken extends UsernamePasswordAuthenticationToken {

    private static final long serialVersionUID = 1L;

    private final long lifecycleRevision;
    private final long authenticatedAtMillis;

    public SessionAuthenticationToken(
            String principal, Collection<? extends GrantedAuthority> authorities) {
        this(principal, authorities, 0);
    }

    public SessionAuthenticationToken(String principal,
            Collection<? extends GrantedAuthority> authorities, long lifecycleRevision) {
        this(principal, authorities, lifecycleRevision, 0);
    }

    public SessionAuthenticationToken(String principal,
            Collection<? extends GrantedAuthority> authorities, long lifecycleRevision,
            long authenticatedAtMillis) {
        super(principal, null, authorities);
        this.lifecycleRevision = lifecycleRevision;
        this.authenticatedAtMillis = authenticatedAtMillis;
    }

    public long authenticatedAtMillis() {
        return authenticatedAtMillis;
    }

    public long lifecycleRevision() {
        return lifecycleRevision;
    }
}
