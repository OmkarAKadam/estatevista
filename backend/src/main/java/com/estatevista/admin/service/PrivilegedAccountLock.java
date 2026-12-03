package com.estatevista.admin.service;

import java.sql.PreparedStatement;

import org.springframework.jdbc.core.ConnectionCallback;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * Serializes privileged account mutations inside one database transaction.
 *
 * <p>A transaction-scoped PostgreSQL advisory lock makes final-owner and
 * last-active-ADMIN checks safe under concurrency: two owners cannot both
 * observe two active owners and then remove each other. The lock is released
 * automatically when the surrounding transaction ends.</p>
 */
@Component
public class PrivilegedAccountLock {

    private static final String ADVISORY_LOCK =
            "SELECT pg_advisory_xact_lock(hashtext(?)::bigint)";
    private static final String LOCK_KEY = "estatevista:privileged-account-mutation";

    private final JdbcTemplate jdbcTemplate;

    public PrivilegedAccountLock(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    /**
     * Acquires the privileged-account lock. Callers must already be inside a
     * transaction; PostgreSQL releases the lock on commit or rollback.
     */
    @org.springframework.transaction.annotation.Transactional(
            propagation = org.springframework.transaction.annotation.Propagation.MANDATORY)
    public void acquire() {
        jdbcTemplate.execute((ConnectionCallback<Void>) connection -> {
            try (PreparedStatement statement = connection.prepareStatement(ADVISORY_LOCK)) {
                statement.setString(1, LOCK_KEY);
                statement.execute();
            }
            return null;
        });
    }
}
