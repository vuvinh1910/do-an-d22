package com.platform.controller;

import com.platform.common.ApiResponse;
import com.platform.dto.openapi.ConfigureChainRequest;
import com.platform.dto.openapi.GenerateTestsRequest;
import com.platform.dto.openapi.GenerateTestsResponse;
import com.platform.dto.openapi.ImportSpecRequest;
import com.platform.dto.openapi.ImportSpecResponse;
import com.platform.dto.openapi.ImportSpecUrlRequest;
import com.platform.dto.testcase.TestCaseDto;
import com.platform.exception.BadRequestException;
import com.platform.security.SecurityUtils;
import com.platform.service.OpenApiPlatformService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.UUID;

@RestController
public class OpenApiController {

    private final OpenApiPlatformService openApiPlatformService;

    public OpenApiController(OpenApiPlatformService openApiPlatformService) {
        this.openApiPlatformService = openApiPlatformService;
    }

    @PostMapping("/api/projects/{projectId}/specs/import")
    public ResponseEntity<ApiResponse<ImportSpecResponse>> importSpec(
            @PathVariable UUID projectId,
            @Valid @RequestBody ImportSpecRequest request
    ) {
        UUID userId = SecurityUtils.getCurrentUserId();
        ImportSpecResponse response = openApiPlatformService.importSpec(
                projectId, request.getFilename(), request.getContent(), userId);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok("OpenAPI spec imported successfully", response));
    }

    @PostMapping(value = "/api/projects/{projectId}/specs/import-file", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<ApiResponse<ImportSpecResponse>> importSpecFile(
            @PathVariable UUID projectId,
            @RequestParam("file") MultipartFile file
    ) {
        if (file == null || file.isEmpty()) {
            throw new BadRequestException("OpenAPI file must not be empty");
        }
        String content;
        try {
            content = new String(file.getBytes(), StandardCharsets.UTF_8);
        } catch (IOException ex) {
            throw new BadRequestException("Failed to read uploaded file: " + ex.getMessage());
        }
        UUID userId = SecurityUtils.getCurrentUserId();
        ImportSpecResponse response = openApiPlatformService.importSpec(
                projectId, file.getOriginalFilename(), content, userId);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok("OpenAPI spec file imported successfully", response));
    }

    @PostMapping("/api/projects/{projectId}/specs/import-url")
    public ResponseEntity<ApiResponse<ImportSpecResponse>> importSpecFromUrl(
            @PathVariable UUID projectId,
            @Valid @RequestBody ImportSpecUrlRequest request
    ) {
        UUID userId = SecurityUtils.getCurrentUserId();
        ImportSpecResponse response = openApiPlatformService.importSpecFromUrl(projectId, request.getUrl(), userId);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok("OpenAPI spec imported from URL successfully", response));
    }

    @DeleteMapping("/api/specs/{specId}")
    public ResponseEntity<ApiResponse<Void>> deleteSpec(@PathVariable UUID specId) {
        UUID userId = SecurityUtils.getCurrentUserId();
        openApiPlatformService.deleteSpec(specId, userId);
        return ResponseEntity.ok(ApiResponse.ok("OpenAPI spec deleted successfully", null));
    }

    @PostMapping("/api/operations/{operationId}/generate-tests")
    public ResponseEntity<ApiResponse<GenerateTestsResponse>> generateTestsForOperation(
            @PathVariable UUID operationId,
            @RequestBody(required = false) GenerateTestsRequest request
    ) {
        UUID userId = SecurityUtils.getCurrentUserId();
        GenerateTestsResponse response = openApiPlatformService.generateTestsForOperation(operationId, request, userId);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok("Test cases generated successfully", response));
    }

    @PostMapping("/api/specs/{specId}/generate-tests")
    public ResponseEntity<ApiResponse<GenerateTestsResponse>> generateTestsForSpec(
            @PathVariable UUID specId,
            @RequestBody(required = false) GenerateTestsRequest request
    ) {
        UUID userId = SecurityUtils.getCurrentUserId();
        GenerateTestsResponse response = openApiPlatformService.generateTestsForSpec(specId, request, userId);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok("Test cases generated for OpenAPI spec", response));
    }

    @PostMapping("/api/test-cases/chain")
    public ResponseEntity<ApiResponse<List<TestCaseDto>>> configureChain(
            @Valid @RequestBody ConfigureChainRequest request
    ) {
        UUID userId = SecurityUtils.getCurrentUserId();
        List<TestCaseDto> updated = openApiPlatformService.configureChain(request, userId);
        return ResponseEntity.ok(ApiResponse.ok("Test case chain configured successfully", updated));
    }
}
