package com.estatevista.dashboard.controller;

import com.estatevista.common.response.ApiResponse;
import com.estatevista.dashboard.dto.AdminDashboardResponse;
import com.estatevista.dashboard.dto.AgentDashboardResponse;
import com.estatevista.dashboard.dto.BuyerDashboardResponse;
import com.estatevista.dashboard.service.DashboardService;

import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Stage 8.2 role-specific dashboard APIs.
 *
 * <p>Each route is role-gated by exact request matchers and re-authorized in the
 * service layer. No client input selects an account or a scope.</p>
 */
@RestController
@RequestMapping("/api/v1/dashboard")
public class DashboardController {

    private final DashboardService dashboardService;

    public DashboardController(DashboardService dashboardService) {
        this.dashboardService = dashboardService;
    }

    @GetMapping("/buyer")
    public ResponseEntity<ApiResponse<BuyerDashboardResponse>> buyer(Authentication authentication) {
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(ApiResponse.success(dashboardService.buyerDashboard(authentication)));
    }

    @GetMapping("/agent")
    public ResponseEntity<ApiResponse<AgentDashboardResponse>> agent(Authentication authentication) {
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(ApiResponse.success(dashboardService.agentDashboard(authentication)));
    }

    @GetMapping("/admin")
    public ResponseEntity<ApiResponse<AdminDashboardResponse>> admin(Authentication authentication) {
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(ApiResponse.success(dashboardService.adminDashboard(authentication)));
    }
}
