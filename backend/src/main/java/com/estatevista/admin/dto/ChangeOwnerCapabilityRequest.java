package com.estatevista.admin.dto;

import java.util.LinkedHashMap;
import java.util.Map;

import com.fasterxml.jackson.annotation.JsonAnySetter;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** Owner-scoped owner-capability grant or revoke request. */
public class ChangeOwnerCapabilityRequest {

    @NotNull(message = "must not be null")
    private Boolean owner;

    @NotBlank(message = "must not be blank")
    @Size(max = 200, message = "must be at most 200 characters")
    private String currentPassword;

    private final Map<String, Object> unknownFields = new LinkedHashMap<>();

    public ChangeOwnerCapabilityRequest() {
    }

    public Boolean getOwner() {
        return owner;
    }

    public void setOwner(Boolean owner) {
        this.owner = owner;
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
