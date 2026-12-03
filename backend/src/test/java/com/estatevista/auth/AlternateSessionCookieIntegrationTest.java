package com.estatevista.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import jakarta.servlet.http.Cookie;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest(properties = {
        "server.servlet.session.cookie.name=EV_STAGE92",
        "server.servlet.session.cookie.secure=true",
        "server.servlet.session.cookie.same-site=Strict"
})
@AutoConfigureMockMvc
@ActiveProfiles("test")
@EnabledIfEnvironmentVariable(named = "TEST_DB_URL", matches = ".+")
@Transactional
class AlternateSessionCookieIntegrationTest {

    private static final String ROOT = "/api/v1/auth";
    private static final String ORIGIN = "http://localhost:5500";
    private static final String COOKIE_NAME = "EV_STAGE92";
    private static final String CSRF = "X-CSRF-TOKEN";

    @Autowired private MockMvc mvc;

    @Test
    void logoutExpiresOnlyTheConfiguredCookieAndInvalidatesOnlyItsSession() throws Exception {
        mvc.perform(post(ROOT + "/register").header(HttpHeaders.ORIGIN, ORIGIN)
                        .contentType(MediaType.APPLICATION_JSON).content("""
                                {"email":"alternate-cookie@example.com","password":"Cookie-Test-Password-92",
                                 "firstName":"Cookie","lastName":"Fixture"}
                                """))
                .andExpect(status().isCreated());

        MvcResult login = login();
        Cookie issued = login.getResponse().getCookie(COOKIE_NAME);
        Cookie otherSession = login().getResponse().getCookie(COOKIE_NAME);
        assertThat(issued).isNotNull();
        assertThat(otherSession).isNotNull();

        MvcResult logout = mvc.perform(post(ROOT + "/logout")
                        .header(HttpHeaders.ORIGIN, ORIGIN)
                        .header(CSRF, login.getResponse().getHeader(CSRF))
                        .cookie(issued, new Cookie("EV_SESSION", "unrelated")))
                .andExpect(status().isOk()).andReturn();

        assertThat(logout.getResponse().getHeaders(HttpHeaders.SET_COOKIE).stream().distinct().count())
                .isEqualTo(1);
        assertThat(logout.getResponse().getCookie("EV_SESSION")).isNull();
        Cookie expired = logout.getResponse().getCookie(COOKIE_NAME);
        assertThat(expired).isNotNull();
        assertThat(expired.getMaxAge()).isZero();
        assertThat(issued.getPath()).isEqualTo("/");
        assertThat(expired.getPath()).isEqualTo(issued.getPath());
        assertThat(issued.getDomain()).isNull();
        assertThat(expired.getDomain()).isNull();
        assertThat(issued.getSecure() && expired.getSecure()).isTrue();
        assertThat(issued.isHttpOnly() && expired.isHttpOnly()).isTrue();
        assertThat(issued.getAttribute("SameSite")).isEqualTo("Strict");
        assertThat(expired.getAttribute("SameSite")).isEqualTo("Strict");

        mvc.perform(get(ROOT + "/me").cookie(issued)).andExpect(status().isUnauthorized());
        mvc.perform(get(ROOT + "/me").cookie(otherSession)).andExpect(status().isOk());
        mvc.perform(get(ROOT + "/me").cookie(login().getResponse().getCookie(COOKIE_NAME)))
                .andExpect(status().isOk());
    }

    private MvcResult login() throws Exception {
        MvcResult bootstrap = mvc.perform(get(ROOT + "/csrf"))
                .andExpect(status().isOk()).andReturn();
        return mvc.perform(post(ROOT + "/login").header(HttpHeaders.ORIGIN, ORIGIN)
                        .cookie(bootstrap.getResponse().getCookie(COOKIE_NAME))
                        .header(CSRF, bootstrap.getResponse().getHeader(CSRF))
                        .contentType(MediaType.APPLICATION_JSON).content("""
                                {"email":"alternate-cookie@example.com","password":"Cookie-Test-Password-92"}
                                """))
                .andExpect(status().isOk()).andReturn();
    }
}
