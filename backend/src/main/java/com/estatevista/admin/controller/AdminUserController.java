package com.estatevista.admin.controller;

import java.util.UUID;

import com.estatevista.admin.dto.ChangeAccountRoleRequest;
import com.estatevista.admin.dto.ChangeAccountStatusRequest;
import com.estatevista.admin.dto.ChangeOwnerCapabilityRequest;
import com.estatevista.admin.dto.CreateManagedAccountRequest;
import com.estatevista.admin.dto.ManagedAccountCreatedResponse;
import com.estatevista.admin.dto.ManagedAccountResponse;
import com.estatevista.admin.dto.UpdateManagedAccountRequest;
import com.estatevista.admin.service.ManagedAccountService;
import com.estatevista.common.exception.ApiException;
import com.estatevista.common.exception.ErrorCode;
import com.estatevista.common.response.ApiResponse;
import com.estatevista.common.validation.UnknownFieldGuard;

import jakarta.validation.Valid;

import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import com.estatevista.property.dto.PagedResponse;
import com.estatevista.user.entity.AccountStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * Owner-scoped management of {@code AGENT} and {@code ADMIN} accounts (S8-D12,
 * S8-D16, S8-D19).
 *
 * <p>The HTTP layer is {@code ADMIN}-gated by the security chain; every service
 * call independently revalidates an {@code ACTIVE} exact-{@code ADMIN} account
 * holding an unrevoked {@code PLATFORM_OWNER} grant from the database. No buyer
 * accounts are exposed. Every response is delivered with {@code no-store}; the
 * raw activation token appears only in the one-time creation response.</p>
 */
@RestController
@RequestMapping("/api/v1/admin/users")
public class AdminUserController {

    private final ManagedAccountService service;

    public AdminUserController(ManagedAccountService service) {
        this.service = service;
    }

    @GetMapping
    public ResponseEntity<PagedResponse<ManagedAccountResponse>> list(
            Authentication authentication,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(required = false) String q,
            @RequestParam(required = false) String role,
            @RequestParam(required = false) AccountStatus status) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(PagedResponse.of(service.list(actorId(authentication), page, size, q, role, status)));
    }

    @PostMapping
    public ResponseEntity<ApiResponse<ManagedAccountCreatedResponse>> create(
            Authentication authentication,
            @Valid @RequestBody CreateManagedAccountRequest request) {
        UnknownFieldGuard.reject(request.unknownFields());
        ManagedAccountCreatedResponse data = service.create(actorId(authentication), request);
        return ResponseEntity.status(HttpStatus.CREATED)
                .cacheControl(CacheControl.noStore())
                .body(ApiResponse.success("Managed account created successfully", data));
    }

    @GetMapping("/{userId}")
    public ResponseEntity<ApiResponse<ManagedAccountResponse>> get(
            Authentication authentication, @PathVariable UUID userId) {
        ManagedAccountResponse data = service.get(actorId(authentication), userId);
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(ApiResponse.success(data));
    }

    @PatchMapping("/{userId}")
    public ResponseEntity<ApiResponse<ManagedAccountResponse>> updateProfile(
            Authentication authentication,
            @PathVariable UUID userId,
            @Valid @RequestBody UpdateManagedAccountRequest request) {
        UnknownFieldGuard.reject(request.unknownFields());
        ManagedAccountResponse data =
                service.updateProfile(actorId(authentication), userId, request);
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(ApiResponse.success(data));
    }

    @PatchMapping("/{userId}/status")
    public ResponseEntity<ApiResponse<ManagedAccountResponse>> changeStatus(
            Authentication authentication,
            @PathVariable UUID userId,
            @Valid @RequestBody ChangeAccountStatusRequest request) {
        UnknownFieldGuard.reject(request.unknownFields());
        ManagedAccountResponse data =
                service.changeStatus(actorId(authentication), userId, request);
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(ApiResponse.success(data));
    }

    @PatchMapping("/{userId}/role")
    public ResponseEntity<ApiResponse<ManagedAccountResponse>> changeRole(
            Authentication authentication,
            @PathVariable UUID userId,
            @Valid @RequestBody ChangeAccountRoleRequest request) {
        UnknownFieldGuard.reject(request.unknownFields());
        ManagedAccountResponse data = service.changeRole(actorId(authentication), userId, request);
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(ApiResponse.success(data));
    }

    @PatchMapping("/{userId}/owner")
    public ResponseEntity<ApiResponse<ManagedAccountResponse>> changeOwner(
            Authentication authentication,
            @PathVariable UUID userId,
            @Valid @RequestBody ChangeOwnerCapabilityRequest request) {
        UnknownFieldGuard.reject(request.unknownFields());
        ManagedAccountResponse data = service.changeOwner(actorId(authentication), userId, request);
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(ApiResponse.success(data));
    }

    @PostMapping("/{userId}/activation")
    public ResponseEntity<ApiResponse<ManagedAccountCreatedResponse>> reissueActivation(
            Authentication authentication, @PathVariable UUID userId,
            @Valid @RequestBody com.estatevista.admin.dto.ReissueActivationRequest request) {
        UnknownFieldGuard.reject(request.unknownFields());
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(ApiResponse.success(
                        service.reissueActivation(actorId(authentication), userId, request.currentPassword())));
    }

    private static UUID actorId(Authentication authentication) {
        if (authentication == null
                || !authentication.isAuthenticated()
                || authentication.getName() == null) {
            throw unauthorized();
        }
        try {
            return UUID.fromString(authentication.getName());
        } catch (IllegalArgumentException exception) {
            throw unauthorized();
        }
    }

    private static ApiException unauthorized() {
        return new ApiException(
                ErrorCode.UNAUTHORIZED, ErrorCode.UNAUTHORIZED.defaultMessage());
    }
}
