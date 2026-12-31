package com.estatevista.user;

import java.net.URI;
import java.time.Instant;
import java.util.UUID;

import com.estatevista.authorization.AccountAuthorizationService;
import com.estatevista.authorization.PlatformRole;
import com.estatevista.common.exception.ApiException;
import com.estatevista.common.exception.ErrorCode;
import com.estatevista.common.validation.PhoneNumberPolicy;
import com.estatevista.common.validation.ValidPhoneNumber;
import com.estatevista.property.PropertyService;
import com.estatevista.property.dto.PagedResponse;
import com.estatevista.property.dto.PropertySummaryResponse;
import com.estatevista.property.entity.PropertyStatus;
import com.estatevista.property.repository.PropertyRepository;
import com.estatevista.user.entity.AccountStatus;
import com.estatevista.user.entity.AgentProfile;
import com.estatevista.user.entity.User;
import com.estatevista.user.repository.AgentProfileRepository;
import com.estatevista.user.repository.UserRepository;
import com.estatevista.workflow.WorkflowSupport;
import com.estatevista.property.image.ImageStorage;
import com.estatevista.property.image.PropertyImageProcessor;
import com.estatevista.property.image.StoredImage;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.web.multipart.MultipartFile;

import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import jakarta.validation.constraints.*;
import com.fasterxml.jackson.annotation.JsonProperty;
import org.springframework.security.core.Authentication;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

@Service
@Transactional(readOnly = true)
public class ProfessionalProfileService {
    private static final Logger log = LoggerFactory.getLogger(ProfessionalProfileService.class);
    public record Edit(@JsonProperty(access = JsonProperty.Access.READ_ONLY) String photoUrl,
            @Size(max = 1000) String biography, @Min(0) @Max(80) Short experienceYears,
            @Size(max = 150) String agencyName, @Size(max = 150) String serviceArea,
            @NotNull AgentProfile.Specialization specialization,
            @ValidPhoneNumber @Size(max = PhoneNumberPolicy.MAX_LENGTH) String businessPhone,
            @Email @Size(max = 255) String businessEmail, boolean publishBusinessContacts) {}
    public record PublicProfile(UUID id, String displayName, String photoUrl, Instant memberSince,
            long publishedPropertyCount, String biography, Short experienceYears, String agencyName,
            String serviceArea, AgentProfile.Specialization specialization, String businessPhone, String businessEmail) {}

    private final AccountAuthorizationService accounts;
    private final UserRepository users;
    private final AgentProfileRepository profiles;
    private final PropertyRepository properties;
    private final PropertyService propertyService;
    private final EntityManager entityManager;
    private final ObjectProvider<ImageStorage> imageStorage;
    private final PropertyImageProcessor imageProcessor;

    public ProfessionalProfileService(AccountAuthorizationService accounts, UserRepository users,
            AgentProfileRepository profiles, PropertyRepository properties, PropertyService propertyService,
            EntityManager entityManager, ObjectProvider<ImageStorage> imageStorage,
            PropertyImageProcessor imageProcessor) {
        this.accounts = accounts;
        this.users = users;
        this.profiles = profiles;
        this.properties = properties;
        this.propertyService = propertyService;
        this.entityManager = entityManager;
        this.imageStorage = imageStorage;
        this.imageProcessor = imageProcessor;
    }

    public PublicProfile publicProfile(UUID agentId) {
        User user = requirePublicAgent(agentId);
        AgentProfile profile = profile(user);
        boolean publish = profile.isPublishBusinessContacts();
        return new PublicProfile(user.getId(), user.getFirstName() + " " + user.getLastName(),
                photoUrl(profile.getProfileImageUrl()), user.getCreatedAt(),
                properties.countByPrimaryAgent_IdAndStatus(agentId, PropertyStatus.PUBLISHED),
                profile.getBio(), profile.getExperienceYears(), profile.getAgencyName(), profile.getServiceArea(),
                profile.getSpecialization(), publish ? profile.getBusinessPhone() : null,
                publish ? profile.getBusinessEmail() : null);
    }

    public PagedResponse<PropertySummaryResponse> listings(UUID agentId,
            int page, int size) {
        requirePublicAgent(agentId);
        return propertyService.listPublicAgent(agentId, page, size);
    }

    public Edit own(Authentication authentication) {
        return editView(profile(requireSelf(authentication)));
    }

    @Transactional
    public Edit update(Authentication authentication, Edit request) {
        User user = requireSelf(authentication);
        entityManager.refresh(user, LockModeType.PESSIMISTIC_WRITE);
        requireSelf(authentication);
        AgentProfile profile = profile(user);
        profile.setBio(WorkflowSupport.text(request.biography()));
        profile.setExperienceYears(request.experienceYears());
        profile.setAgencyName(WorkflowSupport.text(request.agencyName()));
        profile.setServiceArea(WorkflowSupport.text(request.serviceArea()));
        profile.setSpecialization(request.specialization());
        profile.setBusinessPhone(WorkflowSupport.text(request.businessPhone()));
        profile.setBusinessEmail(WorkflowSupport.text(request.businessEmail()));
        profile.setPublishBusinessContacts(request.publishBusinessContacts());
        profiles.save(profile);
        return editView(profile);
    }

    @Transactional
    public String uploadPhoto(Authentication authentication, MultipartFile file) {
        User user = requireSelf(authentication);
        ImageStorage storage = imageStorage.getIfAvailable();
        if (storage == null) throw new ApiException(ErrorCode.SERVICE_UNAVAILABLE, "Image storage is unavailable.");
        var sanitized = imageProcessor.sanitize(file);
        AgentProfile profile = profile(user);
        String previousId = profile.getProfileImageStoragePublicId();
        StoredImage stored = storage.uploadAgentProfile(user.getId(), UUID.randomUUID().toString(), sanitized);
        try {
            profile.setProfileImageUrl(stored.imageUrl());
            profile.setProfileImageStoragePublicId(stored.storagePublicId());
            profiles.saveAndFlush(profile);
        } catch (RuntimeException failure) {
            try { storage.delete(stored.storageProvider(), stored.storagePublicId()); } catch (RuntimeException ignored) { }
            throw new ApiException(ErrorCode.INTERNAL_ERROR, "The photograph could not be saved.");
        }
        if (previousId != null) cleanupAfterCommit(storage, previousId, user.getId());
        return stored.imageUrl();
    }

    @Transactional
    public void removePhoto(Authentication authentication) {
        User user = requireSelf(authentication);
        AgentProfile profile = profile(user);
        String previousId = profile.getProfileImageStoragePublicId();
        profile.setProfileImageUrl(null);
        profile.setProfileImageStoragePublicId(null);
        profiles.saveAndFlush(profile);
        ImageStorage storage = imageStorage.getIfAvailable();
        if (previousId != null && storage != null) cleanupAfterCommit(storage, previousId, user.getId());
    }

    private void cleanupAfterCommit(ImageStorage storage, String publicId, UUID agentId) {
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override public void afterCommit() {
                try {
                    storage.delete("CLOUDINARY", publicId);
                } catch (RuntimeException failure) {
                    log.warn("Agent profile image cleanup deferred agentId={} error={}",
                            agentId, failure.getClass().getSimpleName());
                }
            }
        });
    }

    private User requireSelf(Authentication authentication) {
        var actor = accounts.requireActive(authentication);
        accounts.requireRole(actor, PlatformRole.AGENT);
        return users.findById(actor.id()).orElseThrow();
    }

    private User requirePublicAgent(UUID id) {
        return users.findById(id).filter(user -> user.getAccountStatus() == AccountStatus.ACTIVE
                        && PlatformRole.AGENT.name().equals(user.getRole().getName()))
                .orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND, "Agent profile unavailable"));
    }

    private AgentProfile profile(User user) {
        return profiles.findByUserId(user.getId()).orElseGet(() -> {
            var profile = new AgentProfile();
            profile.setUser(user);
            return profile;
        });
    }

    private static Edit editView(AgentProfile profile) {
        return new Edit(photoUrl(profile.getProfileImageUrl()), profile.getBio(), profile.getExperienceYears(), profile.getAgencyName(),
                profile.getServiceArea(), profile.getSpecialization(), profile.getBusinessPhone(),
                profile.getBusinessEmail(), profile.isPublishBusinessContacts());
    }

    private static String photoUrl(String value) {
        if (value == null) return null;
        try {
            URI uri = URI.create(value);
            if ("https".equalsIgnoreCase(uri.getScheme()) && uri.getHost() != null && uri.getUserInfo() == null) {
                return value;
            }
        } catch (IllegalArgumentException ignored) {
            // Existing invalid media references fall back to the profile's text representation.
        }
        return null;
    }
}
