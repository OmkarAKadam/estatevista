package com.estatevista.auth.oauth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import javax.sql.DataSource;

import com.estatevista.common.exception.ApiException;
import com.estatevista.common.exception.ErrorCode;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;

@SpringBootTest
@ActiveProfiles("test")
@EnabledIfEnvironmentVariable(named = "TEST_DB_URL", matches = ".+")
class GoogleOAuthPersistenceIntegrationTest {
    @Autowired GoogleOAuthAccountService accounts;
    @Autowired JdbcTemplate jdbc;
    @Autowired DataSource dataSource;

    @Test
    void registrationRaceCreatesExactlyOneUserAndIdentity() throws Exception {
        String email = fixtureEmail();
        String firstSubject = UUID.randomUUID().toString();
        String secondSubject = UUID.randomUUID().toString();
        assertThat(race(() -> accounts.authenticateOrRegister(principal(email, firstSubject)),
                () -> accounts.authenticateOrRegister(principal(email, secondSubject))))
                .containsExactlyInAnyOrder("SUCCESS", ErrorCode.CONFLICT.name());
        assertThat(jdbc.queryForObject("select count(*) from users where email = ?", Integer.class, email)).isEqualTo(1);
        assertThat(jdbc.queryForObject("select count(*) from user_external_identities where provider_subject in (?, ?)",
                Integer.class, firstSubject, secondSubject)).isEqualTo(1);
    }

    @Test
    void conflictingSubjectLinksToExactlyOneOfTwoAccounts() throws Exception {
        UUID first = buyer();
        UUID second = buyer();
        var principal = principal(fixtureEmail(), UUID.randomUUID().toString());
        assertThat(race(() -> accounts.linkToExistingUser(first, principal), () -> accounts.linkToExistingUser(second, principal)))
                .containsExactlyInAnyOrder("SUCCESS", ErrorCode.CONFLICT.name());
        assertThat(jdbc.queryForObject("select user_id from user_external_identities where provider_subject = ?",
                UUID.class, principal.subject())).isIn(first, second);
    }

    @Test
    void competingSubjectsCannotBothLinkToSameAccount() throws Exception {
        UUID user = buyer();
        var first = principal(fixtureEmail(), UUID.randomUUID().toString());
        var second = principal(fixtureEmail(), UUID.randomUUID().toString());
        assertThat(race(() -> accounts.linkToExistingUser(user, first), () -> accounts.linkToExistingUser(user, second)))
                .containsExactlyInAnyOrder("SUCCESS", ErrorCode.CONFLICT.name());
        assertThat(jdbc.queryForObject("select count(*) from user_external_identities where user_id = ?",
                Integer.class, user)).isEqualTo(1);
    }

    @Test
    void upgradesPopulatedV22AndEnforcesV23Constraints() {
        String schema = "stage31_" + UUID.randomUUID().toString().replace("-", "");
        var v22 = Flyway.configure().dataSource(dataSource).schemas(schema).target("22").load();
        var latest = Flyway.configure().dataSource(dataSource).schemas(schema).load();
        UUID user = UUID.randomUUID();
        UUID other = UUID.randomUUID();
        String subject = UUID.randomUUID().toString();
        try {
            assertThat(v22.migrate().migrationsExecuted).isEqualTo(22);
            insertBuyer(schema, user, "disposable-hash");
            insertBuyer(schema, other, "disposable-hash");
            assertThat(latest.migrate().migrationsExecuted).isEqualTo(6);
            latest.validate();
            assertThat(jdbc.queryForObject("select password_hash from " + schema + ".users where id = ?",
                    String.class, user)).isEqualTo("disposable-hash");
            assertThat(jdbc.update("update " + schema + ".users set password_hash = null where id = ?", user)).isEqualTo(1);
            insertIdentity(schema, user, "GOOGLE", subject);
            assertThatThrownBy(() -> insertIdentity(schema, other, "GOOGLE", subject))
                    .isInstanceOf(DataIntegrityViolationException.class).hasMessageContaining("provider_subject");
            assertThatThrownBy(() -> insertIdentity(schema, user, "GOOGLE", "different-subject"))
                    .isInstanceOf(DataIntegrityViolationException.class).hasMessageContaining("user_provider");
            assertThatThrownBy(() -> insertIdentity(schema, other, "UNKNOWN", "different-subject"))
                    .isInstanceOf(DataIntegrityViolationException.class).hasMessageContaining("identities_provider");
            assertThatThrownBy(() -> insertIdentity(schema, UUID.randomUUID(), "GOOGLE", "orphan"))
                    .isInstanceOf(DataIntegrityViolationException.class).hasMessageContaining("identities_user");
            jdbc.update("delete from " + schema + ".users where id = ?", user);
            assertThat(jdbc.queryForObject("select count(*) from " + schema + ".user_external_identities", Integer.class)).isZero();
        } finally {
            jdbc.execute("drop schema if exists " + schema + " cascade");
        }
    }

    private static List<String> race(Callable<?> first, Callable<?> second) throws Exception {
        var ready = new CountDownLatch(2);
        var start = new CountDownLatch(1);
        try (var executor = Executors.newVirtualThreadPerTaskExecutor()) {
            var a = executor.submit(() -> runContender(first, ready, start));
            var b = executor.submit(() -> runContender(second, ready, start));
            assertThat(ready.await(5, TimeUnit.SECONDS)).isTrue();
            start.countDown();
            return List.of(a.get(15, TimeUnit.SECONDS), b.get(15, TimeUnit.SECONDS));
        }
    }

    private static String runContender(Callable<?> work, CountDownLatch ready, CountDownLatch start) throws Exception {
        ready.countDown();
        if (!start.await(5, TimeUnit.SECONDS)) throw new IllegalStateException("Race did not start");
        try {
            work.call();
            return "SUCCESS";
        } catch (ApiException exception) {
            return exception.getErrorCode().name();
        }
    }

    private UUID buyer() {
        UUID id = UUID.randomUUID();
        insertBuyer("public", id, "disposable-hash");
        return id;
    }

    private void insertBuyer(String schema, UUID id, String hash) {
        jdbc.update("""
                insert into %s.users (id, role_id, first_name, last_name, email, password_hash, account_status)
                select ?, id, 'Fixture', 'Buyer', ?, ?, 'ACTIVE' from %s.roles where name = 'BUYER'
                """.formatted(schema, schema), id, fixtureEmail(), hash);
    }

    private void insertIdentity(String schema, UUID user, String provider, String subject) {
        jdbc.update("insert into " + schema
                + ".user_external_identities (id, user_id, provider, provider_subject) values (?, ?, ?, ?)",
                UUID.randomUUID(), user, provider, subject);
    }

    private static String fixtureEmail() {
        return "stage31-" + UUID.randomUUID() + "@example.test";
    }

    private static GoogleOAuthAccountService.GooglePrincipal principal(String email, String subject) {
        return new GoogleOAuthAccountService.GooglePrincipal(subject, email, true, "Fixture", "Buyer");
    }
}
