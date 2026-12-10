package com.estatevista.auth;

import java.time.Instant;
import java.util.Locale;
import java.util.UUID;

import com.estatevista.auth.dto.AuthenticatedUserResponse;
import com.estatevista.auth.dto.LoginRequest;
import com.estatevista.auth.dto.RegisterRequest;
import com.estatevista.auth.dto.RegisteredUserResponse;
import com.estatevista.auth.security.CredentialVerificationService;
import com.estatevista.auth.validation.PasswordPolicy;
import com.estatevista.common.exception.ApiException;
import com.estatevista.common.exception.ErrorCode;
import com.estatevista.common.validation.PhoneNumberPolicy;
import com.estatevista.user.entity.AccountStatus;
import com.estatevista.user.entity.Role;
import com.estatevista.user.entity.User;
import com.estatevista.user.repository.RoleRepository;
import com.estatevista.user.repository.UserRepository;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Buyer self-registration (SECURITY_ARCHITECTURE.md §8.8.1).
 *
 * <p>Traditional registration always creates a {@code BUYER}. With email
 * enabled, the buyer starts inactive until email verification. Local fallback
 * registration starts active. Neither role nor status comes from the request.
 * No session is created and the response never
 * contains the password or its hash.</p>
 */
@Service
public class AuthService {

    private static final Logger log = LoggerFactory.getLogger(AuthService.class);

    private static final String BUYER_ROLE = "BUYER";

    private final UserRepository userRepository;
    private final RoleRepository roleRepository;
    private final PasswordEncoder passwordEncoder;
    private final CredentialVerificationService credentialVerificationService;
    private final BuyerEmailLifecycle emailLifecycle;

    public AuthService(
            UserRepository userRepository,
            RoleRepository roleRepository,
            PasswordEncoder passwordEncoder,
            CredentialVerificationService credentialVerificationService,
            BuyerEmailLifecycle emailLifecycle) {
        this.userRepository = userRepository;
        this.roleRepository = roleRepository;
        this.passwordEncoder = passwordEncoder;
        this.credentialVerificationService = credentialVerificationService;
        this.emailLifecycle = emailLifecycle;
    }

    @Transactional
    public RegisteredUserResponse register(RegisterRequest request) {
        boolean activationRequired = registrationRequiresActivation();
        String email = normalizeEmail(request.getEmail());
        if (activationRequired && !com.estatevista.email.BrevoProperties.validAddress(email)) {
            throw new ApiException(ErrorCode.VALIDATION_ERROR, "Enter an email address that can receive activation.");
        }
        String firstName = request.getFirstName().trim();
        String lastName = request.getLastName().trim();
        String phone = PhoneNumberPolicy.normalize(request.getPhone());

        PasswordPolicy.rejectBreachedPassword(request.getPassword());
        PasswordPolicy.rejectContextWords(request.getPassword(), email, firstName, lastName);
        String encoded = activationRequired ? passwordEncoder.encode(request.getPassword()) : null;

        // Fast, friendly conflict response. The functional unique index remains
        // the authoritative guard for concurrent registrations.
        if (userRepository.findByEmailIgnoreCase(email).isPresent()) {
            throw emailConflict();
        }

        Role buyerRole = roleRepository.findByName(BUYER_ROLE)
                .orElseThrow(() -> new IllegalStateException(
                        "Required role is missing from the roles reference table"));

        User user = new User();
        user.setRole(buyerRole);
        user.setFirstName(firstName);
        user.setLastName(lastName);
        user.setEmail(email);
        user.setPhone(phone);
        user.setPasswordHash(activationRequired ? encoded : passwordEncoder.encode(request.getPassword()));
        user.setAccountStatus(activationRequired ? AccountStatus.INACTIVE : AccountStatus.ACTIVE);

        try {
            userRepository.saveAndFlush(user);
        } catch (DataIntegrityViolationException exception) {
            // The only user-level unique constraint is uk_users_email. The raw
            // exception may contain SQL and is deliberately not logged.
            log.debug("Registration rejected by a database constraint");
            throw emailConflict();
        }

        if (activationRequired) emailLifecycle.sendInitialActivation(user);
        log.info("Registered buyer account id={}", user.getId());
        return new RegisteredUserResponse(
                user.getId(),
                user.getFirstName(),
                user.getLastName(),
                user.getEmail(),
                buyerRole.getName(),
                user.getAccountStatus().name());
    }

    public boolean registrationRequiresActivation() {
        return emailLifecycle.activationRequired();
    }

    @Transactional
    public AuthenticatedUserResponse authenticate(LoginRequest request) {
        var verified = credentialVerificationService.verifyForLogin(request.getEmail(), request.getPassword());
        if (verified.isEmpty()) {
            throw invalidCredentials();
        }

        var account = verified.get();
        if (account.accountStatus() != AccountStatus.ACTIVE) {
            throw invalidCredentials();
        }

        User user = userRepository.findById(account.id())
                .orElseThrow(AuthService::invalidCredentials);
        // S8-D14: only a fully verified ACTIVE account reaches this point. The
        // timestamp is server-owned; failed logins never update it.
        user.setLastLoginAt(Instant.now());
        userRepository.save(user);
        long lifecycleRevision = userRepository.accountLifecycleRevision(user.getId());
        return toAuthenticatedUser(user, lifecycleRevision);
    }

    @Transactional(readOnly = true)
    public AuthenticatedUserResponse currentUser(Authentication authentication) {
        User user = requireAuthenticatedUser(authentication);
        if (user.getAccountStatus() != AccountStatus.ACTIVE) {
            throw unauthorized();
        }
        return toAuthenticatedUser(user, 0);
    }

    private User requireAuthenticatedUser(Authentication authentication) {
        if (authentication == null
                || !authentication.isAuthenticated()
                || authentication instanceof AnonymousAuthenticationToken) {
            throw unauthorized();
        }
        UUID userId;
        try {
            userId = UUID.fromString(authentication.getName());
        } catch (IllegalArgumentException exception) {
            throw unauthorized();
        }
        return userRepository.findById(userId).orElseThrow(AuthService::unauthorized);
    }

    private static AuthenticatedUserResponse toAuthenticatedUser(User user, long lifecycleRevision) {
        String roleName = user.getRole() == null ? null : user.getRole().getName();
        String status = user.getAccountStatus() == null ? null : user.getAccountStatus().name();
        return new AuthenticatedUserResponse(
                user.getId(),
                user.getFirstName(),
                user.getLastName(),
                user.getEmail(),
                roleName,
                status,
                lifecycleRevision);
    }

    private static ApiException invalidCredentials() {
        return new ApiException(ErrorCode.UNAUTHORIZED, "Invalid email or password");
    }

    private static ApiException unauthorized() {
        return new ApiException(ErrorCode.UNAUTHORIZED, "Authentication is required");
    }

    static String normalizeEmail(String email) {
        return email == null ? null : email.trim().toLowerCase(Locale.ROOT);
    }


    private static ApiException emailConflict() {
        return new ApiException(
                ErrorCode.CONFLICT,
                "An account with that email address already exists");
    }
}
