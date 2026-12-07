package com.platform.controller;

import com.platform.common.ApiResponse;
import com.platform.dto.variable.EnvironmentVariableRequest;
import com.platform.dto.variable.EnvironmentVariableResponse;
import com.platform.security.SecurityUtils;
import com.platform.service.EnvironmentVariableService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
public class EnvironmentVariableController {

    private final EnvironmentVariableService variableService;

    public EnvironmentVariableController(EnvironmentVariableService variableService) {
        this.variableService = variableService;
    }

    @PostMapping("/api/environments/{id}/variables")
    public ResponseEntity<ApiResponse<EnvironmentVariableResponse>> createVariable(
            @PathVariable UUID id,
            @Valid @RequestBody EnvironmentVariableRequest request
    ) {
        UUID userId = SecurityUtils.getCurrentUserId();
        EnvironmentVariableResponse response = variableService.createVariable(id, request, userId);
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.ok("Variable created successfully", response));
    }

    @GetMapping("/api/environments/{id}/variables")
    public ResponseEntity<ApiResponse<List<EnvironmentVariableResponse>>> getVariables(
            @PathVariable UUID id,
            @RequestParam(defaultValue = "false") boolean reveal
    ) {
        UUID userId = SecurityUtils.getCurrentUserId();
        List<EnvironmentVariableResponse> variables = variableService.getVariablesByEnvironment(id, userId, reveal);
        return ResponseEntity.ok(ApiResponse.ok(variables));
    }

    @PutMapping("/api/variables/{id}")
    public ResponseEntity<ApiResponse<EnvironmentVariableResponse>> updateVariable(
            @PathVariable UUID id,
            @Valid @RequestBody EnvironmentVariableRequest request
    ) {
        UUID userId = SecurityUtils.getCurrentUserId();
        EnvironmentVariableResponse updated = variableService.updateVariable(id, request, userId);
        return ResponseEntity.ok(ApiResponse.ok("Variable updated successfully", updated));
    }

    @DeleteMapping("/api/variables/{id}")
    public ResponseEntity<ApiResponse<Void>> deleteVariable(@PathVariable UUID id) {
        UUID userId = SecurityUtils.getCurrentUserId();
        variableService.deleteVariable(id, userId);
        return ResponseEntity.ok(ApiResponse.ok("Variable deleted successfully", null));
    }
}
