package com.estatevista.workflow.visit;

import java.util.UUID;

import com.estatevista.common.response.ApiResponse;
import com.estatevista.property.dto.PagedResponse;

import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1")
public class VisitController {
    private final VisitService visits;

    public VisitController(VisitService visits) {
        this.visits = visits;
    }

    @PostMapping("/properties/{propertyId}/visits")
    @ResponseStatus(HttpStatus.CREATED)
    public ApiResponse<VisitService.View> create(Authentication actor, @PathVariable UUID propertyId,
            @Valid @RequestBody VisitService.Create request) {
        return ApiResponse.success(visits.create(actor, propertyId, request));
    }

    @GetMapping("/visits")
    public PagedResponse<VisitService.View> list(Authentication actor,
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size,
            @RequestParam(required = false) PropertyVisit.Status status,
            @RequestParam(required = false) UUID propertyId) {
        return visits.list(actor, page, size, status, propertyId);
    }

    @GetMapping("/visits/{id}")
    public ApiResponse<VisitService.View> get(Authentication actor, @PathVariable UUID id) {
        return ApiResponse.success(visits.get(actor, id));
    }

    @PatchMapping("/visits/{id}")
    public ApiResponse<VisitService.View> change(Authentication actor, @PathVariable UUID id,
            @Valid @RequestBody VisitService.Change request) {
        return ApiResponse.success(visits.change(actor, id, request));
    }
}
