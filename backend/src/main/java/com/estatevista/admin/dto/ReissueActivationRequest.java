package com.estatevista.admin.dto;

import java.util.LinkedHashMap;
import java.util.Map;

import com.fasterxml.jackson.annotation.JsonAnySetter;
import com.fasterxml.jackson.annotation.JsonProperty;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public final class ReissueActivationRequest {

    @NotBlank
    @Size(max = 200)
    @JsonProperty(access = JsonProperty.Access.WRITE_ONLY)
    private String currentPassword;

    @JsonAnySetter
    private final Map<String, Object> unknownFields = new LinkedHashMap<>();

    public String currentPassword() {
        return currentPassword;
    }

    public Map<String, Object> unknownFields() {
        return unknownFields;
    }
}
