package com.estatevista.admin.dto;

import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;

import com.estatevista.common.validation.PhoneNumberPolicy;
import com.estatevista.common.validation.ValidPhoneNumber;
import com.fasterxml.jackson.annotation.JsonAnySetter;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Owner-scoped creation of an {@code AGENT} or {@code ADMIN} account.
 *
 * <p>This DTO is a field allowlist. Role, status, owner capability, password
 * hash, identifiers, timestamps, and audit fields are not properties; any such
 * field is captured and rejected by {@code UnknownFieldGuard}. The requesting
 * owner's current password is required and is never logged or audited.</p>
 */
public class CreateManagedAccountRequest {

    @NotBlank(message = "must not be blank")
    @Size(max = 30, message = "must be at most 30 characters")
    private String role;

    @NotBlank(message = "must not be blank")
    @Size(max = 100, message = "must be at most 100 characters")
    private String firstName;

    @NotBlank(message = "must not be blank")
    @Size(max = 100, message = "must be at most 100 characters")
    private String lastName;

    @NotBlank(message = "must not be blank")
    @Email(message = "must be a valid email address")
    @Size(max = 255, message = "must be at most 255 characters")
    private String email;

    @Size(max = PhoneNumberPolicy.MAX_LENGTH, message = "must be at most {max} characters")
    @ValidPhoneNumber
    private String phone;

    @Size(max = 150, message = "must be at most 150 characters")
    private String agencyName;

    @Size(max = 2000, message = "must be at most 2000 characters")
    private String bio;

    @NotBlank(message = "must not be blank")
    @Size(max = 200, message = "must be at most 200 characters")
    private String currentPassword;

    private final Set<String> presentFields = new LinkedHashSet<>();
    private final Map<String, Object> unknownFields = new LinkedHashMap<>();

    public CreateManagedAccountRequest() {
    }

    public String getRole() {
        return role;
    }

    public void setRole(String role) {
        this.role = role;
        presentFields.add("role");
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

    public String getEmail() {
        return email;
    }

    public void setEmail(String email) {
        this.email = email == null ? null : email.trim();
        presentFields.add("email");
    }

    public String getPhone() {
        return phone;
    }

    public void setPhone(String phone) {
        this.phone = phone;
        presentFields.add("phone");
    }

    public String getAgencyName() {
        return agencyName;
    }

    public void setAgencyName(String agencyName) {
        this.agencyName = agencyName;
        presentFields.add("agencyName");
    }

    public String getBio() {
        return bio;
    }

    public void setBio(String bio) {
        this.bio = bio;
        presentFields.add("bio");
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

    public Map<String, Object> unknownFields() {
        return java.util.Collections.unmodifiableMap(unknownFields);
    }
}
