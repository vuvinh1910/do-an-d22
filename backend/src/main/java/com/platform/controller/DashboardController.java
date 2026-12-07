package com.platform.controller;

import com.platform.common.ApiResponse;
import com.platform.dto.dashboard.DashboardMetricsResponse;
import com.platform.security.SecurityUtils;
import com.platform.service.DashboardService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@RequestMapping("/api/projects")
public class DashboardController {

    private final DashboardService dashboardService;

    public DashboardController(DashboardService dashboardService) {
        this.dashboardService = dashboardService;
    }

    @GetMapping("/{projectId}/dashboard")
    public ResponseEntity<ApiResponse<DashboardMetricsResponse>> getDashboardMetrics(@PathVariable UUID projectId) {
        UUID userId = SecurityUtils.getCurrentUserId();
        DashboardMetricsResponse metrics = dashboardService.getDashboardMetrics(projectId, userId);
        return ResponseEntity.ok(ApiResponse.ok(metrics));
    }
}
