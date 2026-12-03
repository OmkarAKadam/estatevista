package com.estatevista.admin.dto;

import java.util.LinkedHashMap;
import java.util.Map;

import com.fasterxml.jackson.annotation.JsonAnySetter;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Owner-scoped account role change request. */
public class ChangeAccountRoleRequest {

    @NotBlank(message = "must not be blank")
    @Size(max = 30, message = "must be at most 30 characters")
    private String role;

    @NotBlank(message = "must not be blank")
    @Size(max = 200, message = "must be at most 200 characters")
    private String currentPassword;

    private final Map<String, Object> unknownFields = new LinkedHashMap<>();

    public ChangeAccountRoleRequest() {
    }

    public String getRole() {
        return role;
    }

    public void setRole(String role) {
        this.role = role;
    }

    public String getCurrentPassword() {
        return currentPassword;
    }

    public void setCurrentPassword(String currentPassword) {
        this.currentPassword = currentPassword;
    }

    @JsonAnySetter
    public void captureUnknownField(String name, Object value) {
        unknownFields.put(name, value);
    }

    public Map<String, Object> unknownFields() {
        return java.util.Collections.unmodifiableMap(unknownFields);
    }
}
