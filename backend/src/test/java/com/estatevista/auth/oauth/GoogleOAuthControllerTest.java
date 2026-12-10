package com.estatevista.auth.oauth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.*;

import java.util.Map;
import java.util.UUID;

import com.estatevista.common.exception.ApiException;
import com.estatevista.security.RateLimitService;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.ResponseEntity;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;

class GoogleOAuthControllerTest {

    GoogleAuthProperties properties = mock(GoogleAuthProperties.class);
    RateLimitService rateLimitService = mock(RateLimitService.class);
    GoogleOAuthAccountService accountService = mock(GoogleOAuthAccountService.class);
    GoogleOAuthController controller;

    @BeforeEach
    void setUp() {
        controller = new GoogleOAuthController(properties, rateLimitService, accountService,
                mock(com.estatevista.audit.AuditEventService.class));
    }

    @Test
    void statusDisabledWhenNotActive() {
        when(properties.active()).thenReturn(false);
        ResponseEntity<Map<String, Object>> response = controller.status(null);
        assertThat(response.getStatusCode().value()).isEqualTo(200);
        assertThat(response.getBody()).containsEntry("enabled", false).containsEntry("linkEligible", false);
    }

    @Test
    void statusShowsLinkEligibleForActiveBuyer() {
        when(properties.active()).thenReturn(true);
        UUID id = UUID.fromString("11111111-1111-1111-1111-111111111111");
        when(accountService.isLinked(id)).thenReturn(false);
        when(accountService.canLink(id)).thenReturn(true);
        var auth = new UsernamePasswordAuthenticationToken(id.toString(), null,
                java.util.List.of(new SimpleGrantedAuthority("ROLE_BUYER")));
        ResponseEntity<Map<String, Object>> response = controller.status(auth);
        assertThat(response.getBody()).containsEntry("enabled", true).containsEntry("linked", false).containsEntry("linkEligible", true);
    }

    @Test
    void linkStartRequiresAuth() {
        when(properties.active()).thenReturn(true);
        MockHttpServletRequest request = new MockHttpServletRequest();
        assertThatThrownBy(() -> controller.startLink(request, null, null))
                .isInstanceOf(ApiException.class)
                .satisfies(ex -> assertThat(((ApiException) ex).getErrorCode().name()).isEqualTo("UNAUTHORIZED"));
    }
}
