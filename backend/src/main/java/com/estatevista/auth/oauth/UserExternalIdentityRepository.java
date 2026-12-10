package com.estatevista.auth.oauth;

import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.*;
import jakarta.persistence.LockModeType;
import org.springframework.data.repository.query.Param;

public interface UserExternalIdentityRepository extends JpaRepository<UserExternalIdentity, UUID> {

    Optional<UserExternalIdentity> findByProviderAndProviderSubject(String provider, String providerSubject);

    boolean existsByProviderAndUserId(String provider, UUID userId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select u.id from User u where lower(u.email) = lower(:email)")
    Optional<UUID> lockUserIdByEmail(@Param("email") String email);

}
