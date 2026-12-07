package com.platform.controller;

import com.platform.common.ApiResponse;
import com.platform.dto.suite.AddTestCaseToSuiteRequest;
import com.platform.dto.suite.TestSuiteRequest;
import com.platform.dto.suite.TestSuiteResponse;
import com.platform.dto.testcase.TestCaseDto;
import com.platform.security.SecurityUtils;
import com.platform.service.TestSuiteService;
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
public class TestSuiteController {

    private final TestSuiteService testSuiteService;

    public TestSuiteController(TestSuiteService testSuiteService) {
        this.testSuiteService = testSuiteService;
    }

    @PostMapping("/api/projects/{projectId}/suites")
    public ResponseEntity<ApiResponse<TestSuiteResponse>> createSuite(
            @PathVariable UUID projectId,
            @Valid @RequestBody TestSuiteRequest request
    ) {
        UUID userId = SecurityUtils.getCurrentUserId();
        TestSuiteResponse response = testSuiteService.createSuite(projectId, request, userId);
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.ok("TestSuite created successfully", response));
    }

    @GetMapping("/api/projects/{projectId}/suites")
    public ResponseEntity<ApiResponse<List<TestSuiteResponse>>> getSuitesByProject(@PathVariable UUID projectId) {
        UUID userId = SecurityUtils.getCurrentUserId();
        List<TestSuiteResponse> suites = testSuiteService.getSuitesByProject(projectId, userId);
        return ResponseEntity.ok(ApiResponse.ok(suites));
    }

    @GetMapping("/api/suites/{id}")
    public ResponseEntity<ApiResponse<TestSuiteResponse>> getSuiteById(@PathVariable UUID id) {
        UUID userId = SecurityUtils.getCurrentUserId();
        TestSuiteResponse suite = testSuiteService.getSuiteById(id, userId);
        return ResponseEntity.ok(ApiResponse.ok(suite));
    }

    @PutMapping("/api/suites/{id}")
    public ResponseEntity<ApiResponse<TestSuiteResponse>> updateSuite(
            @PathVariable UUID id,
            @Valid @RequestBody TestSuiteRequest request
    ) {
        UUID userId = SecurityUtils.getCurrentUserId();
        TestSuiteResponse updated = testSuiteService.updateSuite(id, request, userId);
        return ResponseEntity.ok(ApiResponse.ok("TestSuite updated successfully", updated));
    }

    @DeleteMapping("/api/suites/{id}")
    public ResponseEntity<ApiResponse<Void>> deleteSuite(@PathVariable UUID id) {
        UUID userId = SecurityUtils.getCurrentUserId();
        testSuiteService.deleteSuite(id, userId);
        return ResponseEntity.ok(ApiResponse.ok("TestSuite deleted successfully", null));
    }

    @PostMapping("/api/suites/{suiteId}/test-cases")
    public ResponseEntity<ApiResponse<Void>> addTestCaseToSuite(
            @PathVariable UUID suiteId,
            @Valid @RequestBody AddTestCaseToSuiteRequest request
    ) {
        UUID userId = SecurityUtils.getCurrentUserId();
        testSuiteService.addTestCaseToSuite(suiteId, request, userId);
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.ok("TestCase added to suite successfully", null));
    }

    @DeleteMapping("/api/suites/{suiteId}/test-cases/{testCaseId}")
    public ResponseEntity<ApiResponse<Void>> removeTestCaseFromSuite(
            @PathVariable UUID suiteId,
            @PathVariable UUID testCaseId
    ) {
        UUID userId = SecurityUtils.getCurrentUserId();
        testSuiteService.removeTestCaseFromSuite(suiteId, testCaseId, userId);
        return ResponseEntity.ok(ApiResponse.ok("TestCase removed from suite successfully", null));
    }

    @GetMapping("/api/suites/{suiteId}/test-cases")
    public ResponseEntity<ApiResponse<List<TestCaseDto>>> getTestCasesInSuite(@PathVariable UUID suiteId) {
        UUID userId = SecurityUtils.getCurrentUserId();
        List<TestCaseDto> testCases = testSuiteService.getTestCasesInSuite(suiteId, userId);
        return ResponseEntity.ok(ApiResponse.ok(testCases));
    }
}
