package com.estatevista.auth.oauth;

import java.time.Instant;
import java.util.UUID;

import com.estatevista.user.entity.User;
import jakarta.persistence.*;

@Entity
@Table(name = "user_external_identities",
        uniqueConstraints = {
                @UniqueConstraint(name = "uk_user_external_identities_provider_subject", columnNames = {"provider", "provider_subject"}),
                @UniqueConstraint(name = "uk_user_external_identities_user_provider", columnNames = {"user_id", "provider"})
        })
public class UserExternalIdentity {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @Column(name = "provider", nullable = false, length = 30)
    private String provider;

    @Column(name = "provider_subject", nullable = false, length = 255)
    private String providerSubject;

    @Column(name = "provider_email", length = 255)
    private String providerEmail;

    @Column(name = "provider_email_verified", nullable = false)
    private boolean providerEmailVerified;

    @org.hibernate.annotations.CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "last_authenticated_at")
    private Instant lastAuthenticatedAt;

    public UUID getId() { return id; }
    public User getUser() { return user; }
    public void setUser(User user) { this.user = user; }
    public String getProvider() { return provider; }
    public void setProvider(String provider) { this.provider = provider; }
    public String getProviderSubject() { return providerSubject; }
    public void setProviderSubject(String providerSubject) { this.providerSubject = providerSubject; }
    public String getProviderEmail() { return providerEmail; }
    public void setProviderEmail(String providerEmail) { this.providerEmail = providerEmail; }
    public boolean isProviderEmailVerified() { return providerEmailVerified; }
    public void setProviderEmailVerified(boolean providerEmailVerified) { this.providerEmailVerified = providerEmailVerified; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getLastAuthenticatedAt() { return lastAuthenticatedAt; }
    public void setLastAuthenticatedAt(Instant lastAuthenticatedAt) { this.lastAuthenticatedAt = lastAuthenticatedAt; }
}
