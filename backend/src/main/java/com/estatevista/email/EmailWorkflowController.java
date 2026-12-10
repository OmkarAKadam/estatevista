package com.estatevista.email;

import java.util.Locale;
import java.util.Map;

import com.estatevista.admin.dto.ResetPasswordRequest;
import com.estatevista.auth.BuyerEmailLifecycle;
import com.estatevista.common.exception.ApiException;
import com.estatevista.common.exception.ErrorCode;
import com.estatevista.common.response.ApiResponse;
import com.estatevista.common.validation.UnknownFieldGuard;
import com.estatevista.security.RateLimitService;
import com.fasterxml.jackson.annotation.JsonAnySetter;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class EmailWorkflowController {
    private static final String GENERIC = "If the account is eligible, an email will be requested. Check your inbox.";
    private final BuyerEmailLifecycle buyers;
    private final TransactionalEmailService email;
    private final RateLimitService limiter;

    public EmailWorkflowController(BuyerEmailLifecycle buyers, TransactionalEmailService email,
            RateLimitService limiter) {
        this.buyers = buyers;
        this.email = email;
        this.limiter = limiter;
    }

    public record Address(@NotBlank @Email @Size(max = 254) String email) {
        public Address { if (email != null) email = email.strip().toLowerCase(Locale.ROOT); }
        @JsonAnySetter public void unknown(String key, Object ignored) { rejectField(key); }
    }

    public record Activation(@NotBlank @Pattern(regexp = "[A-Za-z0-9_-]{43}") String token) {
        @JsonAnySetter public void unknown(String key, Object ignored) { rejectField(key); }
        @Override public String toString() { return "Activation request"; }
    }

    public record Contact(
            @NotBlank @Size(min = 2, max = 80) @Pattern(regexp = "[^\\p{Cntrl}]+") String name,
            @NotBlank @Email @Size(max = 120) String email,
            @NotBlank @Pattern(regexp = "general|viewing|buying|selling|other") String subject,
            @NotBlank @Size(min = 20, max = 1200) @Pattern(regexp = "[^\\x00]*") String message) {
        public Contact {
            if (name != null) name = name.strip();
            if (email != null) email = email.strip();
            if (message != null) message = message.strip();
        }
        @JsonAnySetter public void unknown(String key, Object ignored) { rejectField(key); }
        @Override public String toString() { return "Contact request"; }
    }

    @PostMapping("/api/v1/auth/activation/resend")
    public ResponseEntity<ApiResponse<Void>> resend(@Valid @RequestBody Address address, HttpServletRequest request) {
        return requestEmail(address, request, false);
    }

    @PostMapping("/api/v1/auth/recovery/request")
    public ResponseEntity<ApiResponse<Void>> forgot(@Valid @RequestBody Address address, HttpServletRequest request) {
        return requestEmail(address, request, true);
    }

    @PostMapping("/api/v1/auth/activation/confirm")
    public ResponseEntity<ApiResponse<Void>> activate(@Valid @RequestBody Activation body, HttpServletRequest request) {
        limit("activate-buyer", request);
        buyers.activate(body.token());
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(ApiResponse.success("Account activated. You can now sign in.", null));
    }

    @PostMapping("/api/v1/auth/recovery/complete")
    public ResponseEntity<ApiResponse<Void>> recover(@Valid @RequestBody ResetPasswordRequest body,
            HttpServletRequest request) {
        UnknownFieldGuard.reject(body.unknownFields());
        limit("recover-buyer", request);
        buyers.recover(body.getToken(), body.getNewPassword());
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(ApiResponse.success("Password saved. Sign in with your new password.", null));
    }

    @PostMapping("/api/v1/contact")
    public ResponseEntity<ApiResponse<Void>> contact(@Valid @RequestBody Contact body, HttpServletRequest request) {
        limit("contact", request);
        if (!BrevoProperties.validAddress(body.email())) {
            throw new ApiException(ErrorCode.VALIDATION_ERROR, "Enter a valid email address.");
        }
        var result = email.contact(body.name(), body.email(), body.subject(), body.message());
        if (result != BrevoEmailClient.Outcome.ACCEPTED) {
            throw new ApiException(ErrorCode.SERVICE_UNAVAILABLE, "Message acceptance could not be confirmed.");
        }
        return ResponseEntity.accepted().cacheControl(CacheControl.noStore())
                .body(ApiResponse.success("Your message was accepted for delivery.", null));
    }

    private ResponseEntity<ApiResponse<Void>> requestEmail(Address address, HttpServletRequest request, boolean recovery) {
        limit(recovery ? "request-recovery" : "resend-activation", request);
        email.request(() -> buyers.request(address.email(), recovery));
        return ResponseEntity.accepted().cacheControl(CacheControl.noStore()).body(ApiResponse.success(GENERIC, null));
    }

    private void limit(String action, HttpServletRequest request) {
        limiter.acquire(RateLimitService.SCOPE_ACCOUNT_ACTIVATION, action + "|" + request.getRemoteAddr());
    }

    private static void rejectField(String key) {
        UnknownFieldGuard.reject(Map.of(key, true));
    }
}
