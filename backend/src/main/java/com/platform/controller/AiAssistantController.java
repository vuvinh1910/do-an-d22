package com.platform.controller;

import com.platform.common.ApiResponse;
import com.platform.dto.ai.AiResultExplanationResponse;
import com.platform.dto.ai.AiRunAnalysisResponse;
import com.platform.dto.ai.AiSuggestionResponse;
import com.platform.dto.ai.ApproveAiSuggestionRequest;
import com.platform.dto.ai.GenerateAiSuggestionsRequest;
import com.platform.dto.testcase.TestCaseDto;
import com.platform.security.SecurityUtils;
import com.platform.service.AiAssistantService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
public class AiAssistantController {

    private final AiAssistantService aiAssistantService;

    public AiAssistantController(AiAssistantService aiAssistantService) {
        this.aiAssistantService = aiAssistantService;
    }

    @PostMapping("/api/operations/{operationId}/ai-suggestions/generate")
    public ResponseEntity<ApiResponse<List<AiSuggestionResponse>>> generateSuggestions(
            @PathVariable UUID operationId,
            @RequestBody(required = false) GenerateAiSuggestionsRequest request
    ) {
        UUID userId = SecurityUtils.getCurrentUserId();
        List<AiSuggestionResponse> created = aiAssistantService.generateSuggestions(operationId, request, userId);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok("AI test case suggestions generated", created));
    }

    @GetMapping("/api/projects/{projectId}/ai-suggestions")
    public ResponseEntity<ApiResponse<List<AiSuggestionResponse>>> getProjectSuggestions(
            @PathVariable UUID projectId,
            @RequestParam(required = false) String status
    ) {
        UUID userId = SecurityUtils.getCurrentUserId();
        List<AiSuggestionResponse> list = aiAssistantService.getSuggestionsByProject(projectId, status, userId);
        return ResponseEntity.ok(ApiResponse.ok(list));
    }

    @PostMapping("/api/ai-suggestions/{id}/approve")
    public ResponseEntity<ApiResponse<TestCaseDto>> approveSuggestion(
            @PathVariable UUID id,
            @RequestBody(required = false) ApproveAiSuggestionRequest request
    ) {
        UUID userId = SecurityUtils.getCurrentUserId();
        TestCaseDto createdCase = aiAssistantService.approveSuggestion(id, request, userId);
        return ResponseEntity.ok(ApiResponse.ok("AI suggestion approved and added as test case", createdCase));
    }

    @PostMapping("/api/ai-suggestions/{id}/reject")
    public ResponseEntity<ApiResponse<AiSuggestionResponse>> rejectSuggestion(@PathVariable UUID id) {
        UUID userId = SecurityUtils.getCurrentUserId();
        AiSuggestionResponse rejected = aiAssistantService.rejectSuggestion(id, userId);
        return ResponseEntity.ok(ApiResponse.ok("AI suggestion rejected", rejected));
    }

    @DeleteMapping("/api/ai-suggestions/{id}")
    public ResponseEntity<ApiResponse<Void>> deleteSuggestion(@PathVariable UUID id) {
        UUID userId = SecurityUtils.getCurrentUserId();
        aiAssistantService.deleteSuggestion(id, userId);
        return ResponseEntity.ok(ApiResponse.ok("AI suggestion deleted", null));
    }

    @PostMapping("/api/test-runs/{runId}/ai-analysis")
    public ResponseEntity<ApiResponse<AiRunAnalysisResponse>> analyzeTestRun(@PathVariable UUID runId) {
        UUID userId = SecurityUtils.getCurrentUserId();
        AiRunAnalysisResponse analysis = aiAssistantService.analyzeTestRun(runId, userId);
        return ResponseEntity.ok(ApiResponse.ok("AI test run analysis completed", analysis));
    }

    @PostMapping("/api/test-results/{resultId}/ai-explain")
    public ResponseEntity<ApiResponse<AiResultExplanationResponse>> explainTestResult(@PathVariable UUID resultId) {
        UUID userId = SecurityUtils.getCurrentUserId();
        AiResultExplanationResponse explanation = aiAssistantService.explainTestResult(resultId, userId);
        return ResponseEntity.ok(ApiResponse.ok("AI test result explanation completed", explanation));
    }
}
