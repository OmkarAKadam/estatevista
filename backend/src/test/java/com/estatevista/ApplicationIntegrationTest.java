package com.estatevista;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.sql.Connection;

import javax.sql.DataSource;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.core.env.Environment;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

/**
 * Full application-context verification against real PostgreSQL.
 *
 * <p>Unlike the slice tests, this starts the complete application with Flyway,
 * Hibernate validation, Spring Session JDBC, the real security filter chain,
 * and Actuator. It is enabled only when {@code TEST_DB_URL} points at an
 * isolated test database, so a normal database-free build does not silently
 * claim database coverage.</p>
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@EnabledIfEnvironmentVariable(named = "TEST_DB_URL", matches = ".+")
class ApplicationIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private DataSource dataSource;

    @Autowired
    private Flyway flyway;

    @Autowired
    private Environment environment;

    @Test
    void googleStatusIsDisabledByDefault() throws Exception {
        mockMvc.perform(get("/api/v1/auth/oauth/google/status"))
                .andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(jsonPath("$.enabled").value(false))
                .andExpect(jsonPath("$.linked").value(false))
                .andExpect(jsonPath("$.linkEligible").value(false));
        mockMvc.perform(get("/oauth2/authorization/google")).andExpect(status().isNotFound());
    }

    @Test
    void startsWithADatabaseConnectionAndCurrentMigration() throws Exception {
        try (Connection connection = dataSource.getConnection()) {
            assertThat(connection.isValid(2)).isTrue();
        }

        assertThat(flyway.info().all()).hasSize(29);
        assertThat(flyway.info().current()).isNotNull();
        assertThat(flyway.info().current().getVersion().getVersion()).isEqualTo("29");
        assertThat(flyway.info().current().getState().name()).isEqualTo("SUCCESS");
    }

    @Test
    void upgradesAnExistingV19SchemaWithoutGrantingExistingAdminOwnership() {
        String schema = "stage84_upgrade_" + java.util.UUID.randomUUID().toString().replace("-", "");
        var v19 = Flyway.configure().dataSource(dataSource).schemas(schema).target("19").load();
        var latest = Flyway.configure().dataSource(dataSource).schemas(schema).load();
        var jdbc = new org.springframework.jdbc.core.JdbcTemplate(dataSource);
        var existingAdmin = java.util.UUID.randomUUID();
        try {
            assertThat(v19.migrate().migrationsExecuted).isEqualTo(19);
            jdbc.update("""
                    insert into %s.users (id, role_id, first_name, last_name, email, password_hash, account_status)
                    select ?, id, 'Existing', 'Administrator', 'stage84-upgrade@example.com', 'disposable-fixture', 'ACTIVE'
                    from %s.roles where name = 'ADMIN'
                    """.formatted(schema, schema), existingAdmin);
            assertThat(latest.migrate().migrationsExecuted).isEqualTo(10);
            latest.validate();
            assertThat(jdbc.queryForObject("select id from " + schema + ".users", java.util.UUID.class))
                    .isEqualTo(existingAdmin);
            assertThat(jdbc.queryForObject("select count(*) from " + schema + ".owner_authorizations", Long.class))
                    .isZero();
            assertThat(jdbc.queryForObject("select count(*) from " + schema + ".account_action_tokens", Long.class))
                    .isZero();
        } finally {
            jdbc.execute("drop schema if exists " + schema + " cascade");
        }
    }

    @Test
    void v29UpgradePreservesExistingAgentProfile() {
        String schema = "agent_photo_v28_" + java.util.UUID.randomUUID().toString().replace("-", "");
        var v28 = Flyway.configure().dataSource(dataSource).schemas(schema).target("28").load();
        var latest = Flyway.configure().dataSource(dataSource).schemas(schema).load();
        var jdbc = new org.springframework.jdbc.core.JdbcTemplate(dataSource);
        var userId = java.util.UUID.randomUUID();
        var profileId = java.util.UUID.randomUUID();
        try {
            assertThat(v28.migrate().migrationsExecuted).isEqualTo(28);
            jdbc.update("""
                    insert into %s.users (id, role_id, first_name, last_name, email, password_hash, account_status)
                    select ?, id, 'Existing', 'Agent', ?, 'fixture-only', 'ACTIVE' from %s.roles where name='AGENT'
                    """.formatted(schema, schema), userId, userId + "@example.invalid");
            jdbc.update("insert into " + schema + ".agent_profiles (id,user_id,agency_name,profile_image_url) values (?,?,?,?)",
                    profileId, userId, "Existing Agency", "https://res.cloudinary.com/example/image/upload/agent.png");
            assertThat(latest.migrate().migrationsExecuted).isEqualTo(1);
            latest.validate();
            assertThat(jdbc.queryForObject("select agency_name from " + schema + ".agent_profiles where id=?", String.class, profileId))
                    .isEqualTo("Existing Agency");
            assertThat(jdbc.queryForObject("select profile_image_url from " + schema + ".agent_profiles where id=?", String.class, profileId))
                    .contains("agent.png");
            assertThat(jdbc.queryForObject("select profile_image_storage_public_id from " + schema + ".agent_profiles where id=?", String.class, profileId))
                    .isNull();
        } finally {
            jdbc.execute("drop schema if exists " + schema + " cascade");
        }
    }

    @Test
    void hibernateSchemaValidationIsActive() {
        // Context startup executes Hibernate's schema validation; this assertion
        // guards the setting from silently changing to create/drop/update.
        assertThat(environment.getProperty("spring.jpa.hibernate.ddl-auto"))
                .isEqualTo("validate");
        assertThat(environment.getProperty("spring.flyway.enabled")).isEqualTo("true");
    }

    @Test
    void applicationAndActuatorHealthEndpointsArePublic() throws Exception {
        mockMvc.perform(get("/api/v1/health"))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.status").value("UP"))
                .andExpect(jsonPath("$.service").value("estatevista-api"));

        mockMvc.perform(get("/actuator/health"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"))
                .andExpect(jsonPath("$.components").doesNotExist());
    }

    @Test
    void nonHealthActuatorPathsAndWebSocketRemainDenied() throws Exception {
        mockMvc.perform(get("/actuator/beans"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error.code").value("UNAUTHORIZED"));

        mockMvc.perform(get("/actuator/env"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error.code").value("UNAUTHORIZED"));

        mockMvc.perform(get("/ws"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error.code").value("UNAUTHORIZED"));
    }

    @Test
    void unknownApiRouteFallsBackToTheDenyByDefaultChain() throws Exception {
        mockMvc.perform(get("/api/v1/not-implemented"))
                .andExpect(status().isUnauthorized())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.error.code").value("UNAUTHORIZED"))
                .andExpect(jsonPath("$.path").value("/api/v1/not-implemented"));
    }

    @Test
    void credentialedCorsIsAppliedByTheRealSecurityFilterChain() throws Exception {
        mockMvc.perform(options("/api/v1/health")
                        .header(HttpHeaders.ORIGIN, "http://localhost:5500")
                        .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "GET"))
                .andExpect(status().isOk())
                .andExpect(header().string(
                        HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN, "http://localhost:5500"))
                .andExpect(header().string(
                        HttpHeaders.ACCESS_CONTROL_ALLOW_CREDENTIALS, "true"))
                .andExpect(header().string(
                        HttpHeaders.ACCESS_CONTROL_EXPOSE_HEADERS, "X-CSRF-TOKEN, Retry-After"));

        mockMvc.perform(options("/api/v1/health")
                        .header(HttpHeaders.ORIGIN, "http://evil.example.com")
                        .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "GET"))
                .andExpect(status().isForbidden())
                .andExpect(header().doesNotExist(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN));
    }

    @Test
    void tokenlessMutatingRequestIsRejectedBeforeAuthorization() throws Exception {
        mockMvc.perform(post("/api/v1/health")
                        .header(HttpHeaders.ORIGIN, "http://localhost:5500"))
                .andExpect(status().isForbidden())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.error.code").value("FORBIDDEN"));
    }
}
