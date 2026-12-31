package com.estatevista.user;

import java.util.UUID;

import com.estatevista.common.response.ApiResponse;
import com.estatevista.property.dto.PagedResponse;
import com.estatevista.property.dto.PropertySummaryResponse;
import com.estatevista.user.ProfessionalProfileService.Edit;
import com.estatevista.user.ProfessionalProfileService.PublicProfile;

import jakarta.validation.Valid;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import org.springframework.http.MediaType;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/v1/agents")
public class ProfessionalProfileController {
    private final ProfessionalProfileService profiles;

    public ProfessionalProfileController(ProfessionalProfileService profiles) {
        this.profiles = profiles;
    }

    @GetMapping("/{agentId}")
    public ApiResponse<PublicProfile> publicProfile(@PathVariable UUID agentId) {
        return ApiResponse.success(profiles.publicProfile(agentId));
    }

    @GetMapping("/{agentId}/properties")
    public PagedResponse<PropertySummaryResponse> listings(@PathVariable UUID agentId,
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
        return profiles.listings(agentId, page, size);
    }

    @GetMapping("/me/professional-profile")
    public ApiResponse<Edit> own(Authentication authentication) {
        return ApiResponse.success(profiles.own(authentication));
    }

    @PutMapping("/me/professional-profile")
    public ApiResponse<Edit> update(Authentication authentication, @Valid @RequestBody Edit request) {
        return ApiResponse.success(profiles.update(authentication, request));
    }

    @PostMapping(value = "/me/professional-profile/photo", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ApiResponse<String> uploadPhoto(Authentication authentication, @RequestPart("file") MultipartFile file) {
        return ApiResponse.success(profiles.uploadPhoto(authentication, file));
    }

    @DeleteMapping("/me/professional-profile/photo")
    public ApiResponse<Void> removePhoto(Authentication authentication) {
        profiles.removePhoto(authentication);
        return ApiResponse.success(null);
    }
}
