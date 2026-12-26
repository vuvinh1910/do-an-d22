package com.platform.controller;

import com.platform.common.ApiResponse;
import com.platform.dto.testresult.TestRunResultsResponse;
import com.platform.dto.testrun.TestRunCreateRequest;
import com.platform.dto.testrun.TestRunResponse;
import com.platform.security.SecurityUtils;
import com.platform.service.TestResultService;
import com.platform.service.TestRunService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping({"/api/test-runs", "/api/v1/test-runs"})
public class TestRunController {

    private final TestRunService testRunService;
    private final TestResultService testResultService;

    public TestRunController(TestRunService testRunService, TestResultService testResultService) {
        this.testRunService = testRunService;
        this.testResultService = testResultService;
    }

    @PostMapping
    public ResponseEntity<ApiResponse<TestRunResponse>> createTestRun(@Valid @RequestBody TestRunCreateRequest request) {
        UUID userId = SecurityUtils.getCurrentUserId();
        TestRunResponse response = testRunService.createAndTriggerTestRun(request, userId);
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.ok("Test run triggered successfully", response));
    }

    @GetMapping
    public ResponseEntity<ApiResponse<List<TestRunResponse>>> getTestRuns(@RequestParam UUID projectId) {
        UUID userId = SecurityUtils.getCurrentUserId();
        List<TestRunResponse> runs = testRunService.getTestRuns(projectId, userId);
        return ResponseEntity.ok(ApiResponse.ok(runs));
    }

    @GetMapping("/{id}")
    public ResponseEntity<ApiResponse<TestRunResponse>> getTestRunById(@PathVariable UUID id) {
        UUID userId = SecurityUtils.getCurrentUserId();
        TestRunResponse run = testRunService.getTestRunById(id, userId);
        return ResponseEntity.ok(ApiResponse.ok(run));
    }

    @GetMapping("/{id}/results")
    public ResponseEntity<ApiResponse<TestRunResultsResponse>> getTestRunResults(@PathVariable UUID id) {
        UUID userId = SecurityUtils.getCurrentUserId();
        TestRunResultsResponse results = testResultService.getResultsByRunId(id, userId);
        return ResponseEntity.ok(ApiResponse.ok(results));
    }

    @PostMapping("/{id}/cancel")
    public ResponseEntity<ApiResponse<TestRunResponse>> cancelTestRun(@PathVariable UUID id) {
        UUID userId = SecurityUtils.getCurrentUserId();
        TestRunResponse response = testRunService.cancelTestRun(id, userId);
        return ResponseEntity.ok(ApiResponse.ok("Test run cancelled successfully", response));
    }

    @PostMapping("/{id}/rerun")
    public ResponseEntity<ApiResponse<TestRunResponse>> rerunTestRun(@PathVariable UUID id) {
        UUID userId = SecurityUtils.getCurrentUserId();
        TestRunResponse response = testRunService.rerunTestRun(id, userId);
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.ok("Test run re-triggered successfully", response));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<ApiResponse<Void>> deleteTestRun(@PathVariable UUID id) {
        UUID userId = SecurityUtils.getCurrentUserId();
        testRunService.deleteTestRun(id, userId);
        return ResponseEntity.ok(ApiResponse.ok("Test run deleted successfully", null));
    }
}
