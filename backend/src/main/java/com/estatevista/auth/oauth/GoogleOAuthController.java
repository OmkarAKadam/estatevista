package com.estatevista.auth.oauth;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

import com.estatevista.audit.AuditEventService;
import com.estatevista.authorization.SessionAuthenticationToken;
import com.estatevista.common.exception.ApiException;
import com.estatevista.common.exception.ErrorCode;
import com.estatevista.security.RateLimitService;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;

import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.web.bind.annotation.*;

@RestController
@ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
@RequestMapping("/api/v1/auth/oauth/google")
public class GoogleOAuthController {

    private final GoogleAuthProperties properties;
    private final RateLimitService rateLimitService;
    private final GoogleOAuthAccountService accountService;
    private final AuditEventService audit;

    public GoogleOAuthController(GoogleAuthProperties properties, RateLimitService rateLimitService,
            GoogleOAuthAccountService accountService, AuditEventService audit) {
        this.properties = properties;
        this.rateLimitService = rateLimitService;
        this.accountService = accountService;
        this.audit = audit;
    }

    @GetMapping("/status")
    public ResponseEntity<Map<String, Object>> status(Authentication authentication) {
        boolean enabled = properties.active();
        boolean linked = false;
        boolean linkEligible = false;
        if (enabled && authentication != null && authentication.isAuthenticated()) {
            UUID userId = userId(authentication);
            if (userId != null) {
                linked = accountService.isLinked(userId);
                linkEligible = !linked && accountService.canLink(userId);
            }
        }
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(Map.of(
                "enabled", enabled,
                "linked", linked,
                "linkEligible", enabled && linkEligible
        ));
    }

    public record LinkStartRequest(String currentPassword) {}

    @PostMapping("/link/start")
    public ResponseEntity<Map<String, String>> startLink(HttpServletRequest request, Authentication authentication,
            @RequestBody(required = false) LinkStartRequest body) {
        if (!properties.active()) {
            throw new ApiException(ErrorCode.NOT_FOUND, "Google sign-in is not available.");
        }
        UUID userId = userId(authentication);
        HttpSession session = request.getSession(false);
        if (!(authentication instanceof SessionAuthenticationToken token) || userId == null || session == null) {
            throw new ApiException(ErrorCode.UNAUTHORIZED, "Authentication is required");
        }
        session.removeAttribute(GoogleOAuthAuthorizationRequests.PENDING_LINK);
        try {
            rateLimitService.acquire(RateLimitService.SCOPE_LOGIN, "google-link|" + userId);
            accountService.assertCanStartLink(userId, body == null ? null : body.currentPassword());
        } catch (ApiException exception) {
            audit.recordGoogleOAuth(AuditEventService.GoogleOAuthOutcome.LINK_START_REJECTED, userId, request);
            throw exception;
        }
        session.setAttribute(GoogleOAuthAuthorizationRequests.PENDING_LINK,
                new GoogleOAuthAuthorizationRequests.LinkIntent(userId, token.lifecycleRevision(),
                        session.getId(), Instant.now().plusSeconds(600)));
        audit.recordGoogleOAuth(AuditEventService.GoogleOAuthOutcome.LINK_STARTED, userId, request);
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(Map.of("redirectUrl", GoogleOAuthConstants.AUTHORIZATION_PATH + "?link"));
    }

    private static UUID userId(Authentication authentication) {
        if (authentication == null || !authentication.isAuthenticated()) return null;
        try {
            return UUID.fromString(authentication.getName());
        } catch (IllegalArgumentException exception) {
            return null;
        }
    }
}
