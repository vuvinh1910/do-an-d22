package com.platform.controller;

import com.platform.common.ApiResponse;
import com.platform.dto.report.ProjectReportResponse;
import com.platform.dto.report.TestRunDetailedReportResponse;
import com.platform.security.SecurityUtils;
import com.platform.service.ReportService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
public class ReportController {

    private final ReportService reportService;

    public ReportController(ReportService reportService) {
        this.reportService = reportService;
    }

    @GetMapping("/api/projects/{projectId}/reports")
    public ResponseEntity<ApiResponse<ProjectReportResponse>> getProjectReport(@PathVariable UUID projectId) {
        UUID userId = SecurityUtils.getCurrentUserId();
        ProjectReportResponse report = reportService.getProjectReport(projectId, userId);
        return ResponseEntity.ok(ApiResponse.ok(report));
    }

    @GetMapping("/api/test-runs/{id}/report")
    public ResponseEntity<ApiResponse<TestRunDetailedReportResponse>> getTestRunReport(@PathVariable UUID id) {
        UUID userId = SecurityUtils.getCurrentUserId();
        TestRunDetailedReportResponse report = reportService.getTestRunReport(id, userId);
        return ResponseEntity.ok(ApiResponse.ok(report));
    }
}
