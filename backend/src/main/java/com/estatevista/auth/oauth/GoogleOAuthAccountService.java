package com.estatevista.auth.oauth;

import java.time.Instant;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;

import com.estatevista.auth.dto.AuthenticatedUserResponse;
import com.estatevista.common.exception.ApiException;
import com.estatevista.common.exception.ErrorCode;
import com.estatevista.user.entity.AccountStatus;
import com.estatevista.user.entity.Role;
import com.estatevista.user.entity.User;
import com.estatevista.user.repository.RoleRepository;
import com.estatevista.user.repository.UserRepository;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class GoogleOAuthAccountService {

    private static final Logger log = LoggerFactory.getLogger(GoogleOAuthAccountService.class);
    private static final String BUYER_ROLE = "BUYER";

    public record GooglePrincipal(String subject, String email, boolean emailVerified, String givenName, String familyName) {
        public String normalizedEmail() { return email == null ? null : email.trim().toLowerCase(Locale.ROOT); }
    }

    public record GoogleAuthResult(AuthenticatedUserResponse user, boolean newAccount, boolean linked) {}

    private final UserExternalIdentityRepository identities;
    private final UserRepository users;
    private final RoleRepository roles;
    private final PasswordEncoder passwordEncoder;

    public GoogleOAuthAccountService(UserExternalIdentityRepository identities, UserRepository users,
            RoleRepository roles, PasswordEncoder passwordEncoder) {
        this.identities = identities;
        this.users = users;
        this.roles = roles;
        this.passwordEncoder = passwordEncoder;
    }

    @Transactional
    public GoogleAuthResult authenticateOrRegister(GooglePrincipal principal) {
        validatePrincipal(principal);
        Instant now = Instant.now();
        Optional<UserExternalIdentity> existing = identities
                .findByProviderAndProviderSubject(GoogleOAuthConstants.PROVIDER, principal.subject());
        if (existing.isPresent()) {
            UserExternalIdentity identity = existing.get();
            User user = users.findByIdForUpdate(identity.getUser().getId())
                    .orElseThrow(() -> new ApiException(ErrorCode.UNAUTHORIZED, "Authentication is required"));
            ensureLoginAllowed(user);
            identity.setProviderEmail(principal.normalizedEmail());
            identity.setProviderEmailVerified(principal.emailVerified());
            identity.setLastAuthenticatedAt(now);
            identities.save(identity);
            user.setLastLoginAt(now);
            users.save(user);
            return new GoogleAuthResult(toAuthUser(user), false, false);
        }

        String email = principal.normalizedEmail();
        Optional<UUID> emailOwner = identities.lockUserIdByEmail(email);
        if (emailOwner.isPresent()) {
            throw new ApiException(ErrorCode.CONFLICT,
                    "Sign-in could not be completed with this Google account. Use your existing sign-in method or contact support.");
        }

        Role buyerRole = roles.findByName(BUYER_ROLE)
                .orElseThrow(() -> new IllegalStateException("Required role is missing from the roles reference table"));
        String firstName = requireName(principal.givenName(), "first name");
        String lastName = requireName(principal.familyName(), "last name");
        User user = new User();
        user.setRole(buyerRole);
        user.setFirstName(firstName);
        user.setLastName(lastName);
        user.setEmail(email);
        user.setPhone(null);
        user.setPasswordHash(null); // Google-only account; password login is impossible until a password is set.
        user.setAccountStatus(AccountStatus.ACTIVE);
        user.setEmailVerifiedAt(now);
        user.setLastLoginAt(now);
        try {
            users.saveAndFlush(user);
        } catch (DataIntegrityViolationException e) {
            log.debug("Google registration hit uniqueness constraint");
            throw new ApiException(ErrorCode.CONFLICT,
                    "Sign-in could not be completed with this Google account. Use your existing sign-in method.");
        }

        UserExternalIdentity identity = new UserExternalIdentity();
        identity.setUser(user);
        identity.setProvider(GoogleOAuthConstants.PROVIDER);
        identity.setProviderSubject(principal.subject());
        identity.setProviderEmail(email);
        identity.setProviderEmailVerified(true);
        identity.setLastAuthenticatedAt(now);
        try {
            identities.saveAndFlush(identity);
        } catch (DataIntegrityViolationException e) {
            log.debug("Google identity link hit uniqueness constraint");
            throw new ApiException(ErrorCode.CONFLICT, "This Google account is already linked or cannot be used for sign-in.");
        }

        log.info("Registered buyer account via Google id={}", user.getId());
        return new GoogleAuthResult(toAuthUser(user), true, false);
    }

    @Transactional
    public GoogleAuthResult linkToExistingUser(UUID userId, GooglePrincipal principal) {
        validatePrincipal(principal);
        User user = users.findByIdForUpdate(userId).orElseThrow(() -> new ApiException(ErrorCode.UNAUTHORIZED, "Authentication is required"));
        ensureLoginAllowed(user);
        if (identities.existsByProviderAndUserId(GoogleOAuthConstants.PROVIDER, userId)) {
            throw new ApiException(ErrorCode.CONFLICT, "A Google account is already linked to this account.");
        }
        var subjectOwner = identities.findByProviderAndProviderSubject(GoogleOAuthConstants.PROVIDER, principal.subject());
        if (subjectOwner.isPresent()) {
            throw new ApiException(ErrorCode.CONFLICT, "This Google account is already linked to a different EstateVista account.");
        }
        UserExternalIdentity identity = new UserExternalIdentity();
        identity.setUser(user);
        identity.setProvider(GoogleOAuthConstants.PROVIDER);
        identity.setProviderSubject(principal.subject());
        identity.setProviderEmail(principal.normalizedEmail());
        identity.setProviderEmailVerified(true);
        identity.setLastAuthenticatedAt(Instant.now());
        try {
            identities.saveAndFlush(identity);
        } catch (DataIntegrityViolationException e) {
            throw new ApiException(ErrorCode.CONFLICT, "This Google account could not be linked.");
        }
        log.info("Linked Google identity to user id={}", user.getId());
        return new GoogleAuthResult(toAuthUser(user), false, true);
    }

    @Transactional(readOnly = true)
    public void assertCanStartLink(UUID userId, String currentPassword) {
        User user = users.findById(userId).orElseThrow(() -> new ApiException(ErrorCode.UNAUTHORIZED, "Authentication is required"));
        ensureLoginAllowed(user);
        if (identities.existsByProviderAndUserId(GoogleOAuthConstants.PROVIDER, userId)) {
            throw new ApiException(ErrorCode.CONFLICT, "A Google account is already linked to this account.");
        }
        // Explicit authorization: require current password for password-capable accounts.
        if (user.getPasswordHash() != null && !user.getPasswordHash().isBlank()) {
            if (currentPassword == null || currentPassword.isBlank() || !passwordEncoder.matches(currentPassword, user.getPasswordHash())) {
                throw new ApiException(ErrorCode.UNPROCESSABLE_ENTITY, "Current password confirmation is required to link a Google account.");
            }
        } else {
            // No local password exists. Stage 3.1 does not provide a secure re-auth/recovery
            // method for passwordless accounts; linking remains unsupported.
            throw new ApiException(ErrorCode.CONFLICT, "Google account linking is not available for this account.");
        }
    }

    @Transactional(readOnly = true)
    public boolean isLinked(UUID userId) {
        return identities.existsByProviderAndUserId(GoogleOAuthConstants.PROVIDER, userId);
    }

    @Transactional(readOnly = true)
    public boolean canLink(UUID userId) {
        User user = users.findById(userId).orElse(null);
        if (user == null || user.getRole() == null || user.getAccountStatus() != AccountStatus.ACTIVE) return false;
        if (!GoogleOAuthConstants.ALLOWED_LINK_ROLES.contains(user.getRole().getName())) return false;
        if (identities.existsByProviderAndUserId(GoogleOAuthConstants.PROVIDER, userId)) return false;
        return user.getPasswordHash() != null && !user.getPasswordHash().isBlank();
    }

    private void validatePrincipal(GooglePrincipal principal) {
        if (principal == null || principal.subject() == null || principal.subject().isBlank()
                || principal.subject().length() > 255) {
            throw new ApiException(ErrorCode.UNAUTHORIZED, "Google sign-in could not be completed.");
        }
        if (principal.email() == null || principal.normalizedEmail() == null || principal.normalizedEmail().isBlank()) {
            throw new ApiException(ErrorCode.UNAUTHORIZED, "A verified Google email address is required.");
        }
        if (!principal.emailVerified()) {
            throw new ApiException(ErrorCode.UNAUTHORIZED, "A verified Google email address is required.");
        }
        if (principal.normalizedEmail().length() > 255 || !principal.normalizedEmail().matches("[^@\\s]+@[^@\\s]+")) {
            throw new ApiException(ErrorCode.UNAUTHORIZED, "Google sign-in could not be completed.");
        }
    }

    private void ensureLoginAllowed(User user) {
        if (user == null || user.getAccountStatus() != AccountStatus.ACTIVE) {
            throw new ApiException(ErrorCode.UNAUTHORIZED, "Authentication is required");
        }
        String role = user.getRole() == null ? null : user.getRole().getName();
        if (role == null || !GoogleOAuthConstants.ALLOWED_LINK_ROLES.contains(role)) {
            throw new ApiException(ErrorCode.FORBIDDEN, "Google sign-in is not available for this account.");
        }
    }

    private static String requireName(String value, String field) {
        String name = value == null ? "" : value.strip();
        if (name.isBlank() || name.length() > 100 || name.chars().anyMatch(Character::isISOControl)) {
            throw new ApiException(ErrorCode.VALIDATION_ERROR,
                    "Google account did not provide required profile information (" + field + "). Please use standard registration.");
        }
        return name;
    }

    private AuthenticatedUserResponse toAuthUser(User user) {
        return new AuthenticatedUserResponse(user.getId(), user.getFirstName(), user.getLastName(),
                user.getEmail(), user.getRole() == null ? null : user.getRole().getName(),
                user.getAccountStatus() == null ? null : user.getAccountStatus().name(),
                users.accountLifecycleRevision(user.getId()));
    }
}
