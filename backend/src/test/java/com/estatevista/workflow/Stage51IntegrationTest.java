package com.estatevista.workflow;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.*;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;

import com.estatevista.authorization.PlatformRole;
import com.estatevista.common.exception.ApiException;
import com.estatevista.common.exception.ErrorCode;
import com.estatevista.property.PropertyService;
import com.estatevista.property.dto.PropertyStatusChangeRequest;
import com.estatevista.workflow.visit.VisitService;
import com.estatevista.workflow.visit.VisitService.Action;
import com.estatevista.workflow.report.PropertyReport.Category;
import com.estatevista.workflow.report.ReportService;
import com.estatevista.user.ProfessionalProfileService;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import jakarta.validation.Validator;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@EnabledIfEnvironmentVariable(named = "TEST_DB_URL", matches = ".+")
class Stage51IntegrationTest {
    private static final ZoneId IST = ZoneId.of("Asia/Kolkata");
    @Autowired JdbcTemplate jdbc;
    @Autowired VisitService visits;
    @Autowired PropertyService properties;
    @Autowired ReportService reports;
    @Autowired ProfessionalProfileService profiles;
    @Autowired MockMvc mvc;
    @Autowired Validator validator;
    @Autowired PlatformTransactionManager transactions;

    private final List<UUID> users = new ArrayList<>();
    private final List<UUID> listings = new ArrayList<>();
    private Authentication buyer;
    private Authentication otherBuyer;
    private Authentication agent;
    private Authentication otherAgent;
    private Authentication admin;
    private UUID property;
    private LocalDate tomorrow;

    @BeforeEach
    void createFixtures() {
        buyer = account(PlatformRole.BUYER);
        otherBuyer = account(PlatformRole.BUYER);
        agent = account(PlatformRole.AGENT);
        otherAgent = account(PlatformRole.AGENT);
        admin = account(PlatformRole.ADMIN);
        property = listing(agent);
        tomorrow = LocalDate.now(IST).plusDays(1);
    }

    @AfterEach
    void cleanFixtures() {
        for (UUID propertyId : listings) {
            jdbc.update("delete from property_reports where property_id = ?", propertyId);
            jdbc.update("delete from property_visits where property_id = ?", propertyId);
            jdbc.update("delete from audit_logs where entity_id = ?", propertyId);
            jdbc.update("delete from properties where id = ?", propertyId);
        }
        for (UUID user : users) {
            jdbc.update("delete from audit_logs where actor_id = ? or entity_id = ?", user, user);
            jdbc.update("delete from owner_authorizations where user_id = ?", user);
            jdbc.update("delete from agent_profiles where user_id = ?", user);
            jdbc.update("delete from users where id = ?", user);
        }
    }

    @Test
    void simultaneousDuplicatesAndOverlappingConfirmationsAreSerialized() throws Exception {
        var first = new VisitService.Create(tomorrow, LocalTime.of(10, 0), "May I visit?");
        assertThat(race(() -> visits.create(buyer, property, first), () -> visits.create(buyer, property, first)))
                .containsExactlyInAnyOrder("OK", "CONFLICT");
        UUID visit = visits.list(buyer, 0, 20, null, null).data().getFirst().id();
        UUID second = visits.create(otherBuyer, listing(agent),
                new VisitService.Create(tomorrow, LocalTime.of(10, 15), null)).id();
        var confirm = new VisitService.Change(Action.CONFIRM, null, null, null);
        assertThat(race(() -> visits.change(agent, visit, confirm), () -> visits.change(agent, second, confirm)))
                .containsExactlyInAnyOrder("OK", "CONFLICT");
        assertThat(jdbc.queryForObject("select count(*) from notifications where resource_id in (?, ?) "
                + "and type = 'VISIT_CONFIRMED'", Integer.class, visit, second)).isEqualTo(1);
    }

    @Test
    void visitTransitionsPreserveHistoryAndRespectOwnershipAndPropertyAvailability() throws Exception {
        UUID visit = visits.create(buyer, property, new VisitService.Create(tomorrow, LocalTime.of(9, 0), null)).id();
        assertThatThrownBy(() -> visits.get(otherBuyer, visit)).isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> visits.get(otherAgent, visit)).isInstanceOf(ApiException.class);
        assertThat(visits.list(agent, 0, 20, null, null).data()).extracting(VisitService.View::id).containsExactly(visit);
        assertThat(visits.list(otherAgent, 0, 20, null, null).data()).isEmpty();
        assertThatThrownBy(() -> visits.change(agent, visit, new VisitService.Change(Action.DECLINE, null, null, " ")))
                .isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> visits.change(admin, visit, new VisitService.Change(Action.CONFIRM, null, null, null)))
                .isInstanceOf(ApiException.class);
        var suggested = visits.change(agent, visit, new VisitService.Change(Action.PROPOSE, tomorrow, LocalTime.of(18, 30), null));
        assertThat(suggested.scheduledAt()).isNull();
        assertThat(suggested.actions()).doesNotContain(Action.ACCEPT);
        assertThatThrownBy(() -> visits.change(buyer, visit,
                new VisitService.Change(Action.ACCEPT, null, null, null, suggested.proposedAt().minusSeconds(60))))
                .isInstanceOf(ApiException.class);
        var confirmed = visits.change(buyer, visit,
                new VisitService.Change(Action.ACCEPT, null, null, null, suggested.proposedAt()));
        assertThat(confirmed.scheduledAt()).isEqualTo(tomorrow.atTime(18, 30).atZone(IST).toInstant());
        assertThatThrownBy(() -> visits.change(agent, visit, new VisitService.Change(Action.COMPLETE, null, null, null)))
                .isInstanceOf(ApiException.class);

        var request = new PropertyStatusChangeRequest();
        request.setStatus("UNAVAILABLE");
        properties.changeStatus(property, admin, request);
        assertThat(visits.get(buyer, visit).status().name()).isEqualTo("CANCELLED");
        assertThat(visits.get(admin, visit).actions()).isEmpty();
        assertThat(jdbc.queryForObject("select count(*) from notifications where resource_id = ? "
                + "and type = 'VISIT_CANCELLED'", Integer.class, visit)).isEqualTo(2);
        assertThatThrownBy(() -> visits.create(buyer, property, new VisitService.Create(tomorrow, LocalTime.NOON, null)))
                .isInstanceOf(ApiException.class);
        mvc.perform(get("/api/v1/agents/{id}/properties", agent.getName()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.meta.totalElements").value(0));
    }

    @Test
    void elapsedRequestAllowsReplacementAndCompletionRequiresEndOfVisit() {
        var input = new VisitService.Create(tomorrow, LocalTime.NOON, null);
        UUID elapsed = visits.create(buyer, property, input).id();
        jdbc.update("update property_visits set requested_at = now() - interval '1 hour' where id = ?", elapsed);
        assertThat(visits.get(buyer, elapsed).expired()).isTrue();
        assertThatThrownBy(() -> visits.change(agent, elapsed, new VisitService.Change(Action.CONFIRM, null, null, null)))
                .isInstanceOf(ApiException.class);
        UUID current = visits.create(buyer, property, input).id();
        assertThat(visits.get(buyer, elapsed).status().name()).isEqualTo("CANCELLED");
        visits.change(agent, current, new VisitService.Change(Action.CONFIRM, null, null, null));
        jdbc.update("update property_visits set scheduled_at = now() - interval '31 minutes' where id = ?", current);
        assertThat(visits.change(agent, current, new VisitService.Change(Action.COMPLETE, null, null, null))
                .status().name()).isEqualTo("COMPLETED");
        assertThatThrownBy(() -> visits.change(agent, current, new VisitService.Change(Action.COMPLETE, null, null, null)))
                .isInstanceOf(ApiException.class);
    }

    @Test
    void auditReadUsesOwnerBoundaryAndSafeProjection() throws Exception {
        UUID actor = UUID.fromString(admin.getName());
        UUID auditId = UUID.randomUUID();
        jdbc.update("""
                insert into audit_logs (id, actor_id, action, entity_type, entity_id, after_data, request_id, ip_address)
                values (?, ?, 'AUTH_LOGIN_SUCCESS', 'USER', ?, cast(? as jsonb), 'private-request-id', '192.0.2.1')
                """, auditId, actor, actor, "{\"outcome\":\"SUCCESS\",\"sessionId\":\"private-session\",\"reason\":\"secret\"}");
        String route = "/api/v1/admin/audit-history";
        mvc.perform(get(route)).andExpect(status().isUnauthorized());
        mvc.perform(get(route).with(authentication(buyer))).andExpect(status().isForbidden());
        mvc.perform(get(route).param("scope", "SECURITY").with(authentication(admin))).andExpect(status().isForbidden());
        jdbc.update("insert into owner_authorizations (id, user_id, granted_at) values (?, ?, now())",
                UUID.randomUUID(), actor);
        mvc.perform(get(route).param("scope", "SECURITY").param("actorId", actor.toString())
                        .param("action", "AUTH_LOGIN_SUCCESS").with(authentication(admin)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data[0].id").value(auditId.toString()))
                .andExpect(jsonPath("$.data[0].context.outcome").value("SUCCESS"))
                .andExpect(jsonPath("$.data[0].context.sessionId").doesNotExist())
                .andExpect(jsonPath("$.data[0].context.reason").doesNotExist())
                .andExpect(jsonPath("$.data[0].requestId").doesNotExist())
                .andExpect(jsonPath("$.data[0].ipAddress").doesNotExist());
        mvc.perform(get(route).param("size", "101").with(authentication(admin))).andExpect(status().isBadRequest());
    }

    @Test
    void reportQuotaConfidentialityAndModerationAreTransactional() throws Exception {
        var input = new ReportService.Create(Category.INCORRECT_LOCATION, "Check the map");
        assertThat(race(() -> reports.create(buyer, property, input), () -> reports.create(buyer, property, input)))
                .containsExactlyInAnyOrder("OK", "CONFLICT");
        var report = reports.list(buyer, false, 0, 20, null, null, null, null, null).data().getFirst();
        assertThat(report.reporter()).isNull();
        assertThatThrownBy(() -> reports.get(otherBuyer, report.id(), false)).isInstanceOf(ApiException.class);
        var independent = reports.create(otherBuyer, property, input);
        assertThat(reports.get(admin, report.id(), true).reporter().id().toString()).isEqualTo(buyer.getName());
        assertThatThrownBy(() -> reports.change(agent, report.id(),
                new ReportService.Change(ReportService.Action.WARN, "Review the location")))
                .isInstanceOf(ApiException.class);
        assertThat(jdbc.queryForObject("select status from properties where id = ?", String.class, property))
                .isEqualTo("PUBLISHED");
        reports.change(admin, report.id(), new ReportService.Change(ReportService.Action.REVIEW, null));
        var warn = new ReportService.Change(ReportService.Action.WARN, "Review the listing location");
        assertThat(race(() -> reports.change(admin, report.id(), warn), () -> reports.change(admin, report.id(), warn)))
                .containsExactlyInAnyOrder("OK", "CONFLICT");
        assertThat(jdbc.queryForObject("select count(*) from audit_logs where entity_id = ? and action = 'REPORT_WARN'",
                Integer.class, report.id())).isEqualTo(1);
        assertThat(jdbc.queryForObject("select body from notifications where resource_id = ? and type = 'REPORT_WARNING'",
                String.class, property)).doesNotContain(buyer.getName(), input.description());
        UUID visit = visits.create(buyer, property, new VisitService.Create(tomorrow, LocalTime.NOON, null)).id();
        reports.change(admin, independent.id(), new ReportService.Change(ReportService.Action.UNPUBLISH, "Listing unavailable"));
        assertThat(visits.get(buyer, visit).status().name()).isEqualTo("CANCELLED");
        assertThatThrownBy(() -> reports.create(buyer, property, input)).isInstanceOf(ApiException.class);
        for (int i = 0; i < 3; i++) reports.create(buyer, listing(agent), input);
        UUID next = listing(agent);
        UUID competing = listing(agent);
        assertThat(race(() -> reports.create(buyer, next, input), () -> reports.create(buyer, competing, input)))
                .containsExactlyInAnyOrder("OK", ErrorCode.TOO_MANY_REQUESTS.name());
        jdbc.update("update property_reports set created_at = now() - interval '25 hours' where id = ?", report.id());
        assertThat(reports.create(buyer, listing(agent), input).id()).isNotNull();
    }

    @Test
    void moderationRollbackPreservesPropertyVisitReportAuditAndNotificationState() {
        var report = reports.create(buyer, property, new ReportService.Create(Category.INCORRECT_LOCATION, null));
        UUID visit = visits.create(buyer, property, new VisitService.Create(tomorrow, LocalTime.NOON, null)).id();
        new TransactionTemplate(transactions).executeWithoutResult(transaction -> {
            reports.change(admin, report.id(), new ReportService.Change(ReportService.Action.UNPUBLISH, "Fixture reason"));
            transaction.setRollbackOnly();
        });
        assertThat(reports.get(buyer, report.id(), false).status().name()).isEqualTo("PENDING");
        assertThat(visits.get(buyer, visit).status().name()).isEqualTo("PENDING");
        assertThat(jdbc.queryForObject("select status from properties where id = ?", String.class, property))
                .isEqualTo("PUBLISHED");
        assertThat(jdbc.queryForObject("select count(*) from audit_logs where entity_id in (?, ?)",
                Integer.class, property, report.id())).isZero();
        assertThat(jdbc.queryForObject("""
                select count(*) from notifications where resource_id in (?, ?, ?)
                  and type in ('VISIT_CANCELLED', 'REPORT_RESOLVED', 'REPORT_UNPUBLISHED')
                """, Integer.class, property, visit, report.id())).isZero();
    }

    @Test
    void publicProfileUsesActualListingsAndOptInBusinessContacts() throws Exception {
        String route = "/api/v1/agents/" + agent.getName();
        mvc.perform(get(route)).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.publishedPropertyCount").value(1))
                .andExpect(jsonPath("$.data.email").doesNotExist());
        var draft = new ProfessionalProfileService.Edit(null, "Biography", (short) 3, null, null,
                com.estatevista.user.entity.AgentProfile.Specialization.RESIDENTIAL,
                "+91 98765 43210", "business@example.invalid", false);
        profiles.update(agent, draft);
        mvc.perform(get(route)).andExpect(status().isOk()).andExpect(jsonPath("$.data.businessEmail").doesNotExist());
        profiles.update(agent, new ProfessionalProfileService.Edit(null, draft.biography(), draft.experienceYears(),
                null, null, draft.specialization(), draft.businessPhone(), draft.businessEmail(), true));
        mvc.perform(get(route)).andExpect(status().isOk()).andExpect(jsonPath("$.data.businessEmail").value(draft.businessEmail()));
        profiles.update(agent, new ProfessionalProfileService.Edit(null, null, null, null, null,
                com.estatevista.user.entity.AgentProfile.Specialization.COMMERCIAL, null, null, true));
        mvc.perform(get(route)).andExpect(status().isOk()).andExpect(jsonPath("$.data.businessEmail").doesNotExist());
        jdbc.update("update users set account_status = 'SUSPENDED' where id = ?", UUID.fromString(agent.getName()));
        mvc.perform(get(route)).andExpect(status().isNotFound());
        mvc.perform(get(route + "/properties")).andExpect(status().isNotFound());
    }

    @Test
    void professionalProfileRequiresSupportedSpecializationAndValidOptionalFields() {
        var missing = new ProfessionalProfileService.Edit(null, "   ", (short) 2, null, null,
                null, null, "bad-email", false);
        var errors = validator.validate(missing);
        assertThat(errors).extracting(error -> error.getPropertyPath().toString())
                .contains("specialization", "businessEmail");
        var valid = new ProfessionalProfileService.Edit(null, " ", (short) 2, null, null,
                com.estatevista.user.entity.AgentProfile.Specialization.RESIDENTIAL, null, null, false);
        assertThat(validator.validate(valid)).isEmpty();
    }

    private Authentication account(PlatformRole role) {
        UUID id = UUID.randomUUID();
        jdbc.update("""
                insert into users (id, role_id, first_name, last_name, email, password_hash, account_status)
                select ?, r.id, 'Workflow', 'Fixture', ?, 'fixture-only', 'ACTIVE' from roles r where r.name = ?
                """, id, id + "@example.invalid", role.name());
        users.add(id);
        return UsernamePasswordAuthenticationToken.authenticated(id.toString(), null,
                List.of(new SimpleGrantedAuthority(role.authority())));
    }

    private UUID listing(Authentication responsibleAgent) {
        UUID id = UUID.randomUUID();
        jdbc.update("""
                insert into properties (id, title, slug, description, category_id, subtype_id, listing_type,
                    price, currency_code, city, state, country, status, primary_agent_id, created_by, published_at)
                select ?, 'Workflow fixture', ?, 'Verification fixture', s.category_id, s.id, 'SALE',
                    10000, 'INR', 'Pune', 'Maharashtra', 'India', 'PUBLISHED', ?, ?, now()
                from property_subtypes s where s.id = '00000000-0000-0000-0000-000000002001'
                """, id, "workflow-" + id, UUID.fromString(responsibleAgent.getName()), UUID.fromString(admin.getName()));
        listings.add(id);
        return id;
    }

    private static List<String> race(Callable<?> first, Callable<?> second) throws Exception {
        var ready = new CountDownLatch(2);
        try (var executor = Executors.newFixedThreadPool(2)) {
            var one = executor.submit(() -> outcome(ready, first));
            var two = executor.submit(() -> outcome(ready, second));
            return List.of(one.get(), two.get());
        }
    }

    private static String outcome(CountDownLatch ready, Callable<?> operation) throws Exception {
        ready.countDown();
        ready.await();
        try {
            operation.call();
            return "OK";
        } catch (ApiException failure) {
            return failure.getErrorCode().name();
        }
    }
}
