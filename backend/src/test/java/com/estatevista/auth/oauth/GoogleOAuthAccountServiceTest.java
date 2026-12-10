package com.estatevista.auth.oauth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

import java.util.Optional;
import java.util.UUID;

import com.estatevista.auth.oauth.GoogleOAuthAccountService.GooglePrincipal;
import com.estatevista.common.exception.ApiException;
import com.estatevista.user.entity.AccountStatus;
import com.estatevista.user.entity.Role;
import com.estatevista.user.entity.User;
import com.estatevista.user.repository.RoleRepository;
import com.estatevista.user.repository.UserRepository;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;

@ExtendWith(MockitoExtension.class)
class GoogleOAuthAccountServiceTest {

    @Mock UserExternalIdentityRepository identities;
    @Mock UserRepository users;
    @Mock RoleRepository roles;
    @Mock PasswordEncoder passwordEncoder;

    GoogleOAuthAccountService service;

    @BeforeEach
    void setUp() { service = new GoogleOAuthAccountService(identities, users, roles, passwordEncoder); }

    @Test
    void rejectsUnverifiedEmail() {
        var p = new GooglePrincipal("sub-1", "a@example.com", false, "A", "B");
        assertThatThrownBy(() -> service.authenticateOrRegister(p)).isInstanceOf(ApiException.class)
                .hasMessageContaining("verified Google email");
        verifyNoInteractions(identities, users, roles);
    }

    @Test
    void rejectsMissingSubject() {
        var p = new GooglePrincipal(" ", "a@example.com", true, "A", "B");
        assertThatThrownBy(() -> service.authenticateOrRegister(p)).isInstanceOf(ApiException.class);
    }

    @Test
    void existingLinkedBuyerIsAuthenticated() {
        User user = buyer("buyer@example.com", AccountStatus.ACTIVE);
        user.setId(UUID.randomUUID());
        UserExternalIdentity id = new UserExternalIdentity();
        id.setUser(user); id.setProvider(GoogleOAuthConstants.PROVIDER); id.setProviderSubject("sub-1");
        when(identities.findByProviderAndProviderSubject(GoogleOAuthConstants.PROVIDER, "sub-1")).thenReturn(Optional.of(id));
        when(users.findByIdForUpdate(user.getId())).thenReturn(Optional.of(user));
        when(users.save(any(User.class))).thenAnswer(i -> i.getArgument(0));

        var result = service.authenticateOrRegister(new GooglePrincipal("sub-1", "buyer@example.com", true, "A", "B"));
        assertThat(result.newAccount()).isFalse();
        assertThat(result.user().email()).isEqualTo("buyer@example.com");
        verify(identities).save(id);
    }

    @Test
    void suspendedLinkedAccountIsRejected() {
        User user = buyer("buyer@example.com", AccountStatus.SUSPENDED);
        user.setId(UUID.randomUUID());
        UserExternalIdentity id = new UserExternalIdentity();
        id.setUser(user);
        when(identities.findByProviderAndProviderSubject(GoogleOAuthConstants.PROVIDER, "sub-1")).thenReturn(Optional.of(id));
        when(users.findByIdForUpdate(user.getId())).thenReturn(Optional.of(user));
        assertThatThrownBy(() -> service.authenticateOrRegister(new GooglePrincipal("sub-1", "buyer@example.com", true, "A", "B")))
                .isInstanceOf(ApiException.class);
    }

    @Test
    void privilegedLinkedAccountIsRejected() {
        User user = buyer("admin@example.com", AccountStatus.ACTIVE);
        user.getRole().setName("ADMIN");
        UserExternalIdentity id = new UserExternalIdentity();
        id.setUser(user);
        when(identities.findByProviderAndProviderSubject(GoogleOAuthConstants.PROVIDER, "sub-1")).thenReturn(Optional.of(id));
        when(users.findByIdForUpdate(user.getId())).thenReturn(Optional.of(user));
        assertThatThrownBy(() -> service.authenticateOrRegister(new GooglePrincipal("sub-1", "admin@example.com", true, "A", "B")))
                .isInstanceOf(ApiException.class).hasMessageContaining("not available");
    }

    @Test
    void emailConflictDoesNotAutoLinkOrCreate() {
        when(identities.findByProviderAndProviderSubject(GoogleOAuthConstants.PROVIDER, "sub-2")).thenReturn(Optional.empty());
        when(identities.lockUserIdByEmail("existing@example.com")).thenReturn(Optional.of(UUID.randomUUID()));
        assertThatThrownBy(() -> service.authenticateOrRegister(new GooglePrincipal("sub-2", "existing@example.com", true, "A", "B")))
                .isInstanceOf(ApiException.class).hasMessageContaining("existing sign-in method");
        verify(users, never()).saveAndFlush(any());
    }

    @Test
    void newBuyerIsCreatedWhenNoIdentityAndNoEmailOwner() {
        when(identities.findByProviderAndProviderSubject(GoogleOAuthConstants.PROVIDER, "sub-3")).thenReturn(Optional.empty());
        when(identities.lockUserIdByEmail("new@example.com")).thenReturn(Optional.empty());
        Role buyerRole = new Role(); buyerRole.setId(UUID.randomUUID()); buyerRole.setName("BUYER");
        when(roles.findByName("BUYER")).thenReturn(Optional.of(buyerRole));
        when(users.saveAndFlush(any(User.class))).thenAnswer(inv -> { User u = inv.getArgument(0); u.setId(UUID.randomUUID()); return u; });
        when(identities.saveAndFlush(any(UserExternalIdentity.class))).thenAnswer(inv -> inv.getArgument(0));

        var result = service.authenticateOrRegister(new GooglePrincipal("sub-3", "New@Example.com", true, "Jane", "Doe"));
        assertThat(result.newAccount()).isTrue();
        assertThat(result.user().role()).isEqualTo("BUYER");
        assertThat(result.user().email()).isEqualTo("new@example.com");
        verify(users).saveAndFlush(argThat(u -> u.getPasswordHash() == null && u.getAccountStatus() == AccountStatus.ACTIVE));
    }

    @Test
    void linkRequiresCurrentPassword() {
        UUID userId = UUID.randomUUID();
        User user = buyer("buyer@example.com", AccountStatus.ACTIVE);
        user.setId(userId);
        user.setPasswordHash("{bcrypt}hash");
        when(users.findById(userId)).thenReturn(Optional.of(user));
        when(identities.existsByProviderAndUserId(GoogleOAuthConstants.PROVIDER, userId)).thenReturn(false);
        when(passwordEncoder.matches("bad", "{bcrypt}hash")).thenReturn(false);
        assertThatThrownBy(() -> service.assertCanStartLink(userId, "bad")).isInstanceOf(ApiException.class)
                .hasMessageContaining("Current password confirmation is required");
    }

    private static User buyer(String email, AccountStatus status) {
        User u = new User();
        u.setId(UUID.randomUUID());
        Role r = new Role(); r.setName("BUYER");
        u.setRole(r); u.setEmail(email); u.setAccountStatus(status); u.setFirstName("A"); u.setLastName("B");
        return u;
    }
}
