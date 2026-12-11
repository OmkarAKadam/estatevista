package com.estatevista.user;

import java.net.URI;
import java.time.Instant;
import java.util.UUID;

import com.estatevista.authorization.AccountAuthorizationService;
import com.estatevista.authorization.PlatformRole;
import com.estatevista.common.exception.ApiException;
import com.estatevista.common.exception.ErrorCode;
import com.estatevista.common.response.ApiResponse;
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

import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import org.springframework.security.core.Authentication;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/agents")
@Transactional(readOnly = true)
public class ProfessionalProfileController {
    public record Edit(@Size(max = 1000) String biography, @Min(0) @Max(80) Short experienceYears,
            @Size(max = 150) String agencyName, @Size(max = 150) String serviceArea,
            AgentProfile.Specialization specialization,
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

    public ProfessionalProfileController(AccountAuthorizationService accounts, UserRepository users,
            AgentProfileRepository profiles, PropertyRepository properties, PropertyService propertyService,
            EntityManager entityManager) {
        this.accounts = accounts;
        this.users = users;
        this.profiles = profiles;
        this.properties = properties;
        this.propertyService = propertyService;
        this.entityManager = entityManager;
    }

    @GetMapping("/{agentId}")
    public ApiResponse<PublicProfile> publicProfile(@PathVariable UUID agentId) {
        User user = requirePublicAgent(agentId);
        AgentProfile profile = profile(user);
        boolean publish = profile.isPublishBusinessContacts();
        return ApiResponse.success(new PublicProfile(user.getId(), user.getFirstName() + " " + user.getLastName(),
                photoUrl(profile.getProfileImageUrl()), user.getCreatedAt(),
                properties.countByPrimaryAgent_IdAndStatus(agentId, PropertyStatus.PUBLISHED),
                profile.getBio(), profile.getExperienceYears(), profile.getAgencyName(), profile.getServiceArea(),
                profile.getSpecialization(), publish ? profile.getBusinessPhone() : null,
                publish ? profile.getBusinessEmail() : null));
    }

    @GetMapping("/{agentId}/properties")
    public PagedResponse<PropertySummaryResponse> listings(@PathVariable UUID agentId,
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
        requirePublicAgent(agentId);
        return propertyService.listPublicAgent(agentId, page, size);
    }

    @GetMapping("/me/professional-profile")
    public ApiResponse<Edit> own(Authentication authentication) {
        return ApiResponse.success(editView(profile(requireSelf(authentication))));
    }

    @PutMapping("/me/professional-profile")
    @Transactional
    public ApiResponse<Edit> update(Authentication authentication, @Valid @RequestBody Edit request) {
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
        return ApiResponse.success(editView(profile));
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
        return new Edit(profile.getBio(), profile.getExperienceYears(), profile.getAgencyName(),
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
