package com.estatevista.admin.dto;

import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;

import com.estatevista.common.validation.PhoneNumberPolicy;
import com.estatevista.common.validation.ValidPhoneNumber;
import com.fasterxml.jackson.annotation.JsonAnySetter;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Owner-scoped profile update. Only names and phone are writable.
 *
 * <p>Email, role, status, owner capability, password, identifiers, and audit
 * fields are rejected as unknown fields. The owner's current password is
 * required.</p>
 */
public class UpdateManagedAccountRequest {

    @Size(max = 100, message = "must be at most 100 characters")
    private String firstName;

    @Size(max = 100, message = "must be at most 100 characters")
    private String lastName;

    @Size(max = PhoneNumberPolicy.MAX_LENGTH, message = "must be at most {max} characters")
    @ValidPhoneNumber
    private String phone;

    @NotBlank(message = "must not be blank")
    @Size(max = 200, message = "must be at most 200 characters")
    private String currentPassword;

    private final Set<String> presentFields = new LinkedHashSet<>();
    private final Map<String, Object> unknownFields = new LinkedHashMap<>();

    public UpdateManagedAccountRequest() {
    }

    public String getFirstName() {
        return firstName;
    }

    public void setFirstName(String firstName) {
        this.firstName = firstName;
        presentFields.add("firstName");
    }

    public String getLastName() {
        return lastName;
    }

    public void setLastName(String lastName) {
        this.lastName = lastName;
        presentFields.add("lastName");
    }

    public String getPhone() {
        return phone;
    }

    public void setPhone(String phone) {
        this.phone = phone;
        presentFields.add("phone");
    }

    public String getCurrentPassword() {
        return currentPassword;
    }

    public void setCurrentPassword(String currentPassword) {
        this.currentPassword = currentPassword;
        presentFields.add("currentPassword");
    }

    @JsonAnySetter
    public void captureUnknownField(String name, Object value) {
        unknownFields.put(name, value);
    }

    public boolean hasField(String field) {
        return presentFields.contains(field);
    }

    public boolean hasAnyProfileUpdate() {
        return presentFields.contains("firstName")
                || presentFields.contains("lastName")
                || presentFields.contains("phone");
    }

    public Map<String, Object> unknownFields() {
        return java.util.Collections.unmodifiableMap(unknownFields);
    }
}
