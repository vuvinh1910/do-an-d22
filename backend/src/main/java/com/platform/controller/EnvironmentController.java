package com.platform.controller;

import com.platform.common.ApiResponse;
import com.platform.dto.environment.EnvironmentRequest;
import com.platform.dto.environment.EnvironmentResponse;
import com.platform.security.SecurityUtils;
import com.platform.service.EnvironmentService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
public class EnvironmentController {

    private final EnvironmentService environmentService;

    public EnvironmentController(EnvironmentService environmentService) {
        this.environmentService = environmentService;
    }

    @PostMapping("/api/projects/{projectId}/environments")
    public ResponseEntity<ApiResponse<EnvironmentResponse>> createEnvironment(
            @PathVariable UUID projectId,
            @Valid @RequestBody EnvironmentRequest request
    ) {
        UUID userId = SecurityUtils.getCurrentUserId();
        EnvironmentResponse response = environmentService.createEnvironment(projectId, request, userId);
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.ok("Environment created successfully", response));
    }

    @GetMapping("/api/projects/{projectId}/environments")
    public ResponseEntity<ApiResponse<List<EnvironmentResponse>>> getEnvironmentsByProject(@PathVariable UUID projectId) {
        UUID userId = SecurityUtils.getCurrentUserId();
        List<EnvironmentResponse> environments = environmentService.getEnvironmentsByProject(projectId, userId);
        return ResponseEntity.ok(ApiResponse.ok(environments));
    }

    @GetMapping("/api/environments/{id}")
    public ResponseEntity<ApiResponse<EnvironmentResponse>> getEnvironmentById(@PathVariable UUID id) {
        UUID userId = SecurityUtils.getCurrentUserId();
        EnvironmentResponse response = environmentService.getEnvironmentById(id, userId);
        return ResponseEntity.ok(ApiResponse.ok(response));
    }

    @PutMapping("/api/environments/{id}")
    public ResponseEntity<ApiResponse<EnvironmentResponse>> updateEnvironment(
            @PathVariable UUID id,
            @Valid @RequestBody EnvironmentRequest request
    ) {
        UUID userId = SecurityUtils.getCurrentUserId();
        EnvironmentResponse updated = environmentService.updateEnvironment(id, request, userId);
        return ResponseEntity.ok(ApiResponse.ok("Environment updated successfully", updated));
    }

    @DeleteMapping("/api/environments/{id}")
    public ResponseEntity<ApiResponse<Void>> deleteEnvironment(@PathVariable UUID id) {
        UUID userId = SecurityUtils.getCurrentUserId();
        environmentService.deleteEnvironment(id, userId);
        return ResponseEntity.ok(ApiResponse.ok("Environment deleted successfully", null));
    }
}
