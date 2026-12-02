package com.estatevista.admin.controller;

import com.estatevista.admin.dto.ResetPasswordRequest;
import com.estatevista.admin.service.AccountActivationService;
import com.estatevista.common.response.ApiResponse;
import com.estatevista.common.validation.UnknownFieldGuard;

import jakarta.validation.Valid;

import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Purpose-scoped activation endpoint (S8-D18).
 *
 * <p>The public, session-CSRF-protected route accepts only a one-time
 * {@code ACCOUNT_ACTIVATION} token and a new password. It never creates a
 * session, never reveals whether the token or account exists, and is subject
 * to exact Origin/Referer validation plus the dedicated activation rate-limit
 * scope. No password, token, or hash is logged or audited by this layer.</p>
 */
@RestController
@RequestMapping("/api/v1/auth")
public class AccountActivationController {

    private final AccountActivationService activationService;
    public AccountActivationController(AccountActivationService activationService) {
        this.activationService = activationService;
    }

    @PostMapping("/reset-password")
    public ResponseEntity<ApiResponse<Void>> activate(
            @Valid @RequestBody ResetPasswordRequest request) {
        UnknownFieldGuard.reject(request.unknownFields());
        activationService.activate(request);
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(ApiResponse.success("Account activated successfully", null));
    }
}
