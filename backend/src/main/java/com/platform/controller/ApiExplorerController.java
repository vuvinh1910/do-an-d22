package com.platform.controller;

import com.platform.common.ApiResponse;
import com.platform.dto.explorer.ApiOperationDto;
import com.platform.dto.explorer.ApiSpecDto;
import com.platform.security.SecurityUtils;
import com.platform.service.ApiExplorerService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
public class ApiExplorerController {

    private final ApiExplorerService apiExplorerService;

    public ApiExplorerController(ApiExplorerService apiExplorerService) {
        this.apiExplorerService = apiExplorerService;
    }

    @GetMapping("/api/projects/{projectId}/specs")
    public ResponseEntity<ApiResponse<List<ApiSpecDto>>> getSpecsByProject(@PathVariable UUID projectId) {
        UUID userId = SecurityUtils.getCurrentUserId();
        return ResponseEntity.ok(ApiResponse.ok(apiExplorerService.getSpecsByProject(projectId, userId)));
    }

    @GetMapping("/api/specs/{specId}/operations")
    public ResponseEntity<ApiResponse<List<ApiOperationDto>>> getOperationsBySpec(@PathVariable UUID specId) {
        UUID userId = SecurityUtils.getCurrentUserId();
        return ResponseEntity.ok(ApiResponse.ok(apiExplorerService.getOperationsBySpec(specId, userId)));
    }

    @GetMapping("/api/projects/{projectId}/operations")
    public ResponseEntity<ApiResponse<List<ApiOperationDto>>> getOperationsByProject(@PathVariable UUID projectId) {
        UUID userId = SecurityUtils.getCurrentUserId();
        return ResponseEntity.ok(ApiResponse.ok(apiExplorerService.getOperationsByProject(projectId, userId)));
    }
}
