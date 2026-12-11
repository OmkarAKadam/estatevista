package com.estatevista.workflow.report;

import java.time.Instant;
import java.util.UUID;

import com.estatevista.common.response.ApiResponse;
import com.estatevista.property.dto.PagedResponse;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1")
public class ReportController {
    private final ReportService reports;

    public ReportController(ReportService reports) {
        this.reports = reports;
    }

    @PostMapping("/properties/{propertyId}/reports")
    @ResponseStatus(HttpStatus.CREATED)
    public ApiResponse<ReportService.View> create(Authentication actor, @PathVariable UUID propertyId,
            @Valid @RequestBody ReportService.Create request) {
        return ApiResponse.success(reports.create(actor, propertyId, request));
    }

    @GetMapping("/reports")
    public PagedResponse<ReportService.View> list(Authentication actor,
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
        return reports.list(actor, false, page, size, null, null, null, null, null);
    }

    @GetMapping("/reports/{id}")
    public ApiResponse<ReportService.View> get(Authentication actor, @PathVariable UUID id) {
        return ApiResponse.success(reports.get(actor, id, false));
    }

    @GetMapping("/admin/reports")
    public PagedResponse<ReportService.View> adminList(Authentication actor,
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size,
            @RequestParam(required = false) PropertyReport.Status status,
            @RequestParam(required = false) PropertyReport.Category category,
            @RequestParam(required = false) UUID propertyId,
            @RequestParam(required = false) Instant from, @RequestParam(required = false) Instant to) {
        return reports.list(actor, true, page, size, status, category, propertyId, from, to);
    }

    @GetMapping("/admin/reports/{id}")
    public ApiResponse<ReportService.View> adminGet(Authentication actor, @PathVariable UUID id) {
        return ApiResponse.success(reports.get(actor, id, true));
    }

    @PatchMapping("/admin/reports/{id}")
    public ApiResponse<ReportService.View> change(Authentication actor, @PathVariable UUID id,
            @Valid @RequestBody ReportService.Change request) {
        return ApiResponse.success(reports.change(actor, id, request));
    }
}
