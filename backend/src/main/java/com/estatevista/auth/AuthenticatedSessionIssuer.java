package com.estatevista.auth;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.PriorityQueue;

import com.estatevista.audit.AuditEventService;
import com.estatevista.auth.dto.AuthenticatedUserResponse;
import com.estatevista.auth.dto.LoginRequest;
import com.estatevista.authorization.PlatformRole;
import com.estatevista.authorization.SessionAuthenticationToken;
import com.estatevista.common.exception.ApiException;
import com.estatevista.common.exception.ErrorCode;
import com.estatevista.config.SecureCsrfTokenRepository;

import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.session.Session;
import org.springframework.session.SessionRepository;
import org.springframework.session.jdbc.JdbcIndexedSessionRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Serializes authentication, persisted replacement and eviction on the account row. */
@Service
@ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
public class AuthenticatedSessionIssuer {

    private static final String CONTEXT = HttpSessionSecurityContextRepository.SPRING_SECURITY_CONTEXT_KEY;
    private static final int PAGE_SIZE = 32;
    private static final Comparator<Session> OLDEST_FIRST =
            Comparator.comparing(Session::getCreationTime).thenComparing(Session::getId);

    public record Issued(AuthenticatedUserResponse user, String id, List<String> revoked) {
        @Override
        public String toString() {
            return "Issued authenticated session";
        }
    }

    private final AuthService auth;
    private final JdbcIndexedSessionRepository sessions;
    private final AuthenticatedSessionPolicy policy;
    private final AuditEventService audit;
    private final JdbcTemplate jdbc;

    public AuthenticatedSessionIssuer(AuthService auth, JdbcIndexedSessionRepository sessions,
            AuthenticatedSessionPolicy policy, AuditEventService audit, JdbcTemplate jdbc) {
        this.auth = auth;
        this.sessions = sessions;
        this.policy = policy;
        this.audit = audit;
        this.jdbc = jdbc;
    }

    @Transactional
    public Issued issue(LoginRequest request, String previousId, CsrfToken csrf) {
        var user = auth.authenticate(request);
        return issueAuthenticatedUser(user, previousId, csrf, true);
    }

    @Transactional
    public Issued issueAuthenticatedUser(AuthenticatedUserResponse user, String previousId, CsrfToken csrf, boolean auditLoginSuccess) {
        var role = PlatformRole.fromDatabaseName(user.role()).orElseThrow(this::unauthorized);
        var revoked = new ArrayList<String>();
        if (previousId != null) {
            int removed = jdbc.update("delete from spring_session where session_id = ?", previousId);
            if (removed != 1) throw unauthorized();
            revoked.add(previousId);
        }

        // Bounded pages cover legacy sessions while the account lock protects new admissions.
        var retained = new PriorityQueue<>(OLDEST_FIRST);
        int evictions = 0;
        String after = "";
        List<String> page;
        do {
            page = jdbc.queryForList("""
                    select session_id from spring_session
                    where principal_name = ? and session_id > ?
                      and expiry_time > floor(extract(epoch from clock_timestamp()) * 1000)::bigint
                    order by session_id limit ?
                    """, String.class, user.id().toString(), after, PAGE_SIZE);
            for (String candidateId : page) {
                after = candidateId;
                Session candidate = sessions.findById(candidateId);
                if (candidate == null) continue;
                if (candidate.getAttribute(CONTEXT) instanceof SecurityContext context
                        && context.getAuthentication() instanceof SessionAuthenticationToken token
                        && user.id().toString().equals(token.getName())
                        && token.lifecycleRevision() == user.lifecycleRevision()
                        && policy.valid(candidateId, token, role)) {
                    retained.add(candidate);
                    if (retained.size() >= AuthenticatedSessionPolicy.MAX_SESSIONS) {
                        String id = retained.remove().getId();
                        sessions.deleteById(id);
                        revoked.add(id);
                        evictions++;
                    }
                } else {
                    sessions.deleteById(candidateId);
                }
            }
        } while (page.size() == PAGE_SIZE);

        String id = persistSession(sessions, user, role, csrf);
        if (auditLoginSuccess) {
            audit.recordSessionIssuanceInTransaction(user.id(), evictions);
        } else if (evictions > 0) {
            audit.recordSessionEvictionsInTransaction(user.id(), evictions);
        }
        return new Issued(user, id, List.copyOf(revoked));
    }

    private static <S extends Session> String persistSession(SessionRepository<S> repository,
            AuthenticatedUserResponse user, PlatformRole role, CsrfToken csrf) {
        S next = repository.createSession();
        next.setMaxInactiveInterval(AuthenticatedSessionPolicy.idle(role));
        var context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(new SessionAuthenticationToken(user.id().toString(),
                List.of(new SimpleGrantedAuthority(role.authority())), user.lifecycleRevision(),
                next.getCreationTime().toEpochMilli()));
        next.setAttribute(CONTEXT, context);
        next.setAttribute(SecureCsrfTokenRepository.CSRF_SESSION_ATTRIBUTE_NAME, csrf);
        repository.save(next);
        return next.getId();
    }

    private ApiException unauthorized() {
        return new ApiException(ErrorCode.UNAUTHORIZED, ErrorCode.UNAUTHORIZED.defaultMessage());
    }
}
