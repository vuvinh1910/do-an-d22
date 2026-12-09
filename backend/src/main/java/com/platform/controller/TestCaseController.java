package com.platform.controller;

import com.platform.common.ApiResponse;
import com.platform.dto.testcase.CreateTestCaseRequest;
import com.platform.dto.testcase.TestCaseDto;
import com.platform.security.SecurityUtils;
import com.platform.service.TestCaseService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
public class TestCaseController {

    private final TestCaseService testCaseService;

    public TestCaseController(TestCaseService testCaseService) {
        this.testCaseService = testCaseService;
    }

    @PostMapping("/api/projects/{projectId}/test-cases")
    public ResponseEntity<ApiResponse<TestCaseDto>> createTestCase(
            @PathVariable UUID projectId,
            @Valid @RequestBody CreateTestCaseRequest request
    ) {
        UUID userId = SecurityUtils.getCurrentUserId();
        TestCaseDto created = testCaseService.createTestCase(projectId, request, userId);
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.ok("TestCase created successfully", created));
    }

    @GetMapping("/api/projects/{projectId}/test-cases")
    public ResponseEntity<ApiResponse<List<TestCaseDto>>> getTestCasesByProject(@PathVariable UUID projectId) {
        UUID userId = SecurityUtils.getCurrentUserId();
        List<TestCaseDto> cases = testCaseService.getTestCasesByProject(projectId, userId);
        return ResponseEntity.ok(ApiResponse.ok(cases));
    }

    @GetMapping("/api/test-cases/{id}")
    public ResponseEntity<ApiResponse<TestCaseDto>> getTestCaseById(@PathVariable UUID id) {
        UUID userId = SecurityUtils.getCurrentUserId();
        TestCaseDto testCase = testCaseService.getTestCaseById(id, userId);
        return ResponseEntity.ok(ApiResponse.ok(testCase));
    }

    @PutMapping("/api/test-cases/{id}")
    public ResponseEntity<ApiResponse<TestCaseDto>> updateTestCase(
            @PathVariable UUID id,
            @Valid @RequestBody CreateTestCaseRequest request
    ) {
        UUID userId = SecurityUtils.getCurrentUserId();
        TestCaseDto updated = testCaseService.updateTestCase(id, request, userId);
        return ResponseEntity.ok(ApiResponse.ok("TestCase updated successfully", updated));
    }

    @DeleteMapping("/api/test-cases/{id}")
    public ResponseEntity<ApiResponse<Void>> deleteTestCase(@PathVariable UUID id) {
        UUID userId = SecurityUtils.getCurrentUserId();
        testCaseService.deleteTestCase(id, userId);
        return ResponseEntity.ok(ApiResponse.ok("TestCase deleted successfully", null));
    }
}
