package com.estatevista.admin.dto;

import java.util.LinkedHashMap;
import java.util.Map;

import com.estatevista.auth.validation.ValidPassword;
import com.fasterxml.jackson.annotation.JsonAnySetter;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;

/**
 * Purpose-scoped password reset/activation request.
 *
 * <p>Stage 8.4 only accepts {@code ACCOUNT_ACTIVATION} tokens. The DTO contains
 * no role, status, identifier, or email property; the token alone identifies the
 * target account and the purpose. The raw token and password are never logged
 * or audited.</p>
 */
public class ResetPasswordRequest {

    @NotBlank(message = "must not be blank")
    @Size(max = 200, message = "must be at most 200 characters")
    private String token;

    @NotEmpty(message = "must not be empty")
    @ValidPassword
    private String newPassword;

    private final Map<String, Object> unknownFields = new LinkedHashMap<>();

    public ResetPasswordRequest() {
    }

    public String getToken() {
        return token;
    }

    public void setToken(String token) {
        this.token = token == null ? null : token.trim();
    }

    public String getNewPassword() {
        return newPassword;
    }

    public void setNewPassword(String newPassword) {
        this.newPassword = newPassword;
    }

    @JsonAnySetter
    public void captureUnknownField(String name, Object value) {
        unknownFields.put(name, value);
    }

    public Map<String, Object> unknownFields() {
        return java.util.Collections.unmodifiableMap(unknownFields);
    }
}
