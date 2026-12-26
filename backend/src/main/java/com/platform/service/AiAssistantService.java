package com.platform.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.platform.dto.ai.AiResultExplanationResponse;
import com.platform.dto.ai.AiRunAnalysisResponse;
import com.platform.dto.ai.AiSuggestionResponse;
import com.platform.dto.ai.ApproveAiSuggestionRequest;
import com.platform.dto.ai.GenerateAiSuggestionsRequest;
import com.platform.dto.testcase.TestCaseDto;
import com.platform.entity.AiSuggestionEntity;
import com.platform.entity.ApiOperationEntity;
import com.platform.entity.ApiSpecEntity;
import com.platform.entity.TestCaseEntity;
import com.platform.entity.TestResultEntity;
import com.platform.entity.TestRunEntity;
import com.platform.entity.TestSuiteEntity;
import com.platform.entity.TestSuiteTestCaseEntity;
import com.platform.exception.BadRequestException;
import com.platform.exception.ResourceNotFoundException;
import com.platform.repository.AiSuggestionRepository;
import com.platform.repository.ApiOperationRepository;
import com.platform.repository.ApiSpecRepository;
import com.platform.repository.TestCaseRepository;
import com.platform.repository.TestResultRepository;
import com.platform.repository.TestRunRepository;
import com.platform.repository.TestSuiteTestCaseRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

@Service
public class AiAssistantService {

    private static final Logger log = LoggerFactory.getLogger(AiAssistantService.class);
    private static final String HEURISTIC_MODEL = "heuristic-openapi-analyzer-v1";
    private static final Pattern PATH_PARAM_PATTERN = Pattern.compile("\\{([^{}]+)}");

    private final AiSuggestionRepository aiSuggestionRepository;
    private final ApiOperationRepository apiOperationRepository;
    private final ApiSpecRepository apiSpecRepository;
    private final TestCaseRepository testCaseRepository;
    private final TestSuiteTestCaseRepository suiteTestCaseRepository;
    private final TestRunRepository testRunRepository;
    private final TestResultRepository testResultRepository;
    private final ProjectService projectService;
    private final TestSuiteService testSuiteService;
    private final TestRunService testRunService;
    private final ObjectMapper objectMapper;
    private final HttpClient httpClient;

    @Value("${app.ai.api-url:}")
    private String aiApiUrl;

    @Value("${app.ai.api-key:}")
    private String aiApiKey;

    @Value("${app.ai.model:gpt-4o-mini}")
    private String aiModel;

    public AiAssistantService(
            AiSuggestionRepository aiSuggestionRepository,
            ApiOperationRepository apiOperationRepository,
            ApiSpecRepository apiSpecRepository,
            TestCaseRepository testCaseRepository,
            TestSuiteTestCaseRepository suiteTestCaseRepository,
            TestRunRepository testRunRepository,
            TestResultRepository testResultRepository,
            ProjectService projectService,
            TestSuiteService testSuiteService,
            TestRunService testRunService,
            ObjectMapper objectMapper
    ) {
        this.aiSuggestionRepository = aiSuggestionRepository;
        this.apiOperationRepository = apiOperationRepository;
        this.apiSpecRepository = apiSpecRepository;
        this.testCaseRepository = testCaseRepository;
        this.suiteTestCaseRepository = suiteTestCaseRepository;
        this.testRunRepository = testRunRepository;
        this.testResultRepository = testResultRepository;
        this.projectService = projectService;
        this.testSuiteService = testSuiteService;
        this.testRunService = testRunService;
        this.objectMapper = objectMapper;
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(10))
                .build();
    }

    @Transactional
    public List<AiSuggestionResponse> generateSuggestions(
            UUID operationId,
            GenerateAiSuggestionsRequest request,
            UUID userId
    ) {
        ApiOperationEntity operation = apiOperationRepository.findById(operationId)
                .orElseThrow(() -> new ResourceNotFoundException("API Operation not found with id: " + operationId));
        ApiSpecEntity spec = apiSpecRepository.findById(operation.getSpecId())
                .orElseThrow(() -> new ResourceNotFoundException("API Spec not found with id: " + operation.getSpecId()));
        projectService.getAccessibleProject(spec.getProjectId(), userId);
        projectService.requireWriteAccess(spec.getProjectId(), userId);

        String promptContext = request != null && request.getPromptContext() != null
                ? request.getPromptContext().trim()
                : "";
        int maxSuggestions = request != null && request.getMaxSuggestions() != null
                ? Math.max(1, Math.min(request.getMaxSuggestions(), 8))
                : 4;

        List<CandidateSuggestion> candidates = null;
        String usedModel = HEURISTIC_MODEL;

        if (isExternalLlmConfigured()) {
            try {
                candidates = invokeExternalLlmForSuggestions(operation, promptContext, maxSuggestions);
                if (candidates != null && !candidates.isEmpty()) {
                    usedModel = aiModel;
                }
            } catch (Exception ex) {
                log.warn("External LLM suggestion call failed, falling back to heuristic analyzer: {}", ex.getMessage());
            }
        }

        if (candidates == null || candidates.isEmpty()) {
            candidates = generateHeuristicSuggestions(operation, promptContext, maxSuggestions);
            usedModel = HEURISTIC_MODEL;
        }

        List<AiSuggestionResponse> savedResponses = new ArrayList<>(candidates.size());
        for (CandidateSuggestion candidate : candidates) {
            AiSuggestionEntity entity = AiSuggestionEntity.builder()
                    .projectId(spec.getProjectId())
                    .operationId(operation.getId())
                    .modelName(usedModel)
                    .promptContext(promptContext.isEmpty() ? null : promptContext)
                    .rationale(candidate.rationale())
                    .suggestedCase(candidate.suggestedCase())
                    .status("PENDING")
                    .build();
            AiSuggestionEntity saved = aiSuggestionRepository.save(entity);
            savedResponses.add(toResponse(saved, operation));
        }
        return savedResponses;
    }

    @Transactional(readOnly = true)
    public List<AiSuggestionResponse> getSuggestionsByProject(UUID projectId, String status, UUID userId) {
        projectService.getAccessibleProject(projectId, userId);

        List<AiSuggestionEntity> entities = (status != null && !status.isBlank() && !"ALL".equalsIgnoreCase(status))
                ? aiSuggestionRepository.findByProjectIdAndStatusOrderByCreatedAtDesc(projectId, status.trim().toUpperCase())
                : aiSuggestionRepository.findByProjectIdOrderByCreatedAtDesc(projectId);

        List<UUID> opIds = entities.stream()
                .map(AiSuggestionEntity::getOperationId)
                .distinct()
                .collect(Collectors.toList());
        Map<UUID, ApiOperationEntity> opsById = apiOperationRepository.findAllById(opIds).stream()
                .collect(Collectors.toMap(ApiOperationEntity::getId, Function.identity()));

        return entities.stream()
                .map(e -> toResponse(e, opsById.get(e.getOperationId())))
                .collect(Collectors.toList());
    }

    @Transactional
    public TestCaseDto approveSuggestion(UUID suggestionId, ApproveAiSuggestionRequest request, UUID userId) {
        AiSuggestionEntity suggestion = aiSuggestionRepository.findById(suggestionId)
                .orElseThrow(() -> new ResourceNotFoundException("AI Suggestion not found with id: " + suggestionId));
        UUID projectId = resolveProjectId(suggestion);
        projectService.getAccessibleProject(projectId, userId);
        projectService.requireWriteAccess(projectId, userId);

        if (!"PENDING".equalsIgnoreCase(suggestion.getStatus())) {
            throw new BadRequestException("AI Suggestion has already been reviewed (status=" + suggestion.getStatus() + ")");
        }

        UUID targetSuiteId = null;
        if (request != null && request.getSuiteId() != null) {
            TestSuiteEntity suite = testSuiteService.getAccessibleSuite(request.getSuiteId(), userId);
            if (!suite.getProjectId().equals(projectId)) {
                throw new BadRequestException("Target TestSuite does not belong to the same project");
            }
            targetSuiteId = suite.getId();
        }

        JsonNode suggested = suggestion.getSuggestedCase();
        String name = suggested.path("name").asText("AI Suggested Test Case");
        String testType = suggested.path("testType").asText("NEGATIVE").toUpperCase();
        JsonNode reqTemplate = suggested.has("requestTemplate") ? suggested.get("requestTemplate") : suggested.get("request");
        JsonNode assertions = suggested.has("assertionRules") ? suggested.get("assertionRules") : suggested.get("assertions");
        JsonNode extractions = suggested.has("extractionRules")
                ? suggested.get("extractionRules")
                : (suggested.has("extractions") ? suggested.get("extractions") : objectMapper.createArrayNode());

        if (reqTemplate == null || !reqTemplate.isObject() || assertions == null || !assertions.isArray()) {
            throw new BadRequestException("AI suggestion payload is missing valid requestTemplate or assertionRules");
        }

        int orderIndex = targetSuiteId != null
                ? (int) suiteTestCaseRepository.countBySuiteId(targetSuiteId) + 1
                : 0;

        TestCaseEntity created = TestCaseEntity.builder()
                .projectId(projectId)
                .suiteId(targetSuiteId)
                .operationId(suggestion.getOperationId())
                .name(name.length() > 255 ? name.substring(0, 255) : name)
                .testType(testType)
                .requestTemplate(reqTemplate)
                .assertionRules(assertions)
                .extractionRules(extractions)
                .orderIndex(orderIndex)
                .isActive(true)
                .build();

        TestCaseEntity savedCase = testCaseRepository.save(created);

        if (targetSuiteId != null && !suiteTestCaseRepository.existsBySuiteIdAndTestCaseId(targetSuiteId, savedCase.getId())) {
            suiteTestCaseRepository.save(TestSuiteTestCaseEntity.builder()
                    .suiteId(targetSuiteId)
                    .testCaseId(savedCase.getId())
                    .orderIndex(orderIndex)
                    .build());
        }

        suggestion.setStatus("APPROVED");
        suggestion.setReviewedBy(userId);
        suggestion.setReviewedAt(Instant.now());
        aiSuggestionRepository.save(suggestion);

        return TestCaseDto.builder()
                .id(savedCase.getId())
                .projectId(savedCase.getProjectId())
                .suiteId(savedCase.getSuiteId())
                .operationId(savedCase.getOperationId())
                .name(savedCase.getName())
                .testType(savedCase.getTestType())
                .requestTemplate(savedCase.getRequestTemplate())
                .assertionRules(savedCase.getAssertionRules())
                .extractionRules(savedCase.getExtractionRules())
                .orderIndex(savedCase.getOrderIndex())
                .isActive(savedCase.getIsActive())
                .createdAt(savedCase.getCreatedAt())
                .updatedAt(savedCase.getUpdatedAt())
                .build();
    }

    @Transactional
    public AiSuggestionResponse rejectSuggestion(UUID suggestionId, UUID userId) {
        AiSuggestionEntity suggestion = aiSuggestionRepository.findById(suggestionId)
                .orElseThrow(() -> new ResourceNotFoundException("AI Suggestion not found with id: " + suggestionId));
        UUID projectId = resolveProjectId(suggestion);
        projectService.getAccessibleProject(projectId, userId);
        projectService.requireWriteAccess(projectId, userId);

        if (!"PENDING".equalsIgnoreCase(suggestion.getStatus())) {
            throw new BadRequestException("AI Suggestion has already been reviewed (status=" + suggestion.getStatus() + ")");
        }

        suggestion.setStatus("REJECTED");
        suggestion.setReviewedBy(userId);
        suggestion.setReviewedAt(Instant.now());
        AiSuggestionEntity saved = aiSuggestionRepository.save(suggestion);

        ApiOperationEntity op = apiOperationRepository.findById(saved.getOperationId()).orElse(null);
        return toResponse(saved, op);
    }

    @Transactional
    public void deleteSuggestion(UUID suggestionId, UUID userId) {
        AiSuggestionEntity suggestion = aiSuggestionRepository.findById(suggestionId)
                .orElseThrow(() -> new ResourceNotFoundException("AI Suggestion not found with id: " + suggestionId));
        UUID projectId = resolveProjectId(suggestion);
        projectService.getAccessibleProject(projectId, userId);
        projectService.requireWriteAccess(projectId, userId);
        aiSuggestionRepository.delete(suggestion);
    }

    @Transactional
    public AiRunAnalysisResponse analyzeTestRun(UUID runId, UUID userId) {
        TestRunEntity run = testRunRepository.findById(runId)
                .orElseThrow(() -> new ResourceNotFoundException("TestRun not found with id: " + runId));
        projectService.getAccessibleProject(run.getProjectId(), userId);

        testRunService.syncRunStatus(run);

        List<TestResultEntity> results = testResultRepository.findByTestRunIdOrderByCreatedAtAsc(runId);
        List<UUID> tcIds = results.stream()
                .map(TestResultEntity::getTestCaseId)
                .filter(id -> id != null)
                .distinct()
                .collect(Collectors.toList());
        Map<UUID, TestCaseEntity> casesById = tcIds.isEmpty()
                ? Map.of()
                : testCaseRepository.findAllById(tcIds).stream()
                        .collect(Collectors.toMap(TestCaseEntity::getId, Function.identity()));

        int passed = 0;
        int failed = 0;
        List<TestResultEntity> failedResults = new ArrayList<>();
        for (TestResultEntity r : results) {
            if ("PASSED".equalsIgnoreCase(r.getStatus())) {
                passed++;
            } else if ("FAILED".equalsIgnoreCase(r.getStatus()) || "ERROR".equalsIgnoreCase(r.getStatus())) {
                failed++;
                failedResults.add(r);
            }
        }

        if (failedResults.isEmpty()) {
            return AiRunAnalysisResponse.builder()
                    .testRunId(runId)
                    .modelUsed(isExternalLlmConfigured() ? aiModel : HEURISTIC_MODEL)
                    .overallSeverity("HEALTHY")
                    .summary("All " + passed + " executed test cases passed with zero assertion or contract violations.")
                    .totalTests(results.size())
                    .passedTests(passed)
                    .failedTests(0)
                    .findings(List.of())
                    .analyzedAt(Instant.now())
                    .build();
        }

        List<AiRunAnalysisResponse.Finding> findings = buildHeuristicFindings(failedResults, casesById);
        String severity = computeOverallSeverity(findings);
        String summary = buildRunSummary(results.size(), passed, failed, findings);
        String modelUsed = HEURISTIC_MODEL;

        if (isExternalLlmConfigured()) {
            try {
                String llmSummary = invokeExternalLlmForSummary(results.size(), passed, failed, findings);
                if (llmSummary != null && !llmSummary.isBlank()) {
                    summary = llmSummary;
                    modelUsed = aiModel;
                }
            } catch (Exception ex) {
                log.warn("External LLM run analysis failed, using structured heuristic summary: {}", ex.getMessage());
            }
        }

        return AiRunAnalysisResponse.builder()
                .testRunId(runId)
                .modelUsed(modelUsed)
                .overallSeverity(severity)
                .summary(summary)
                .totalTests(results.size())
                .passedTests(passed)
                .failedTests(failed)
                .findings(findings)
                .analyzedAt(Instant.now())
                .build();
    }

    @Transactional(readOnly = true)
    public AiResultExplanationResponse explainTestResult(UUID resultId, UUID userId) {
        TestResultEntity result = testResultRepository.findById(resultId)
                .orElseThrow(() -> new ResourceNotFoundException("TestResult not found: " + resultId));
        TestRunEntity run = testRunRepository.findById(result.getTestRunId())
                .orElseThrow(() -> new ResourceNotFoundException("TestRun not found: " + result.getTestRunId()));
        projectService.getAccessibleProject(run.getProjectId(), userId);

        TestCaseEntity tc = result.getTestCaseId() != null
                ? testCaseRepository.findById(result.getTestCaseId()).orElse(null)
                : null;

        String testCaseName = tc != null && tc.getName() != null ? tc.getName() : "Test Case";
        String testType = tc != null && tc.getTestType() != null ? tc.getTestType() : "UNKNOWN";
        String endpoint = resolveEndpoint(result, tc);
        String status = result.getStatus() != null ? result.getStatus().toUpperCase() : "UNKNOWN";
        long latency = result.getResponseTimeMs() != null ? result.getResponseTimeMs() : 0L;
        String whatWasTested = describeTestTypeIntent(testType, endpoint);
        List<String> assertionExplanations = explainAssertions(result.getAssertionDetails());

        String severity;
        String issueType;
        String plainSummary;
        String rootCause;
        String recommendation;

        if ("PASSED".equals(status)) {
            severity = "HEALTHY";
            issueType = "PASSED";
            plainSummary = String.format(
                    "Ca kiểm thử ĐẠT: API %s trả về HTTP %s trong %d ms và thỏa mãn toàn bộ %d tiêu chí kiểm tra.",
                    endpoint,
                    result.getHttpStatus() != null ? result.getHttpStatus() : "OK",
                    latency,
                    assertionExplanations.size()
            );
            rootCause = "Phản hồi thực tế khớp hoàn toàn với đặc tả OpenAPI và các quy tắc Assertion đã cấu hình.";
            recommendation = latency > 1000
                    ? "Chức năng đúng nhưng thời gian phản hồi (" + latency + " ms) khá chậm — cân nhắc tối ưu truy vấn DB hoặc thêm cache."
                    : "Không cần sửa lỗi. Có thể giữ ca kiểm thử này trong bộ Regression để chống lỗi hồi quy.";
        } else if ("SKIPPED".equals(status)) {
            severity = "MEDIUM";
            issueType = "SKIPPED";
            plainSummary = "Ca kiểm thử BỊ BỎ QUA (SKIPPED) do bước trước đó trong chuỗi đã thất bại hoặc phiên chạy bị dừng sớm.";
            rootCause = result.getErrorMessage() != null
                    ? result.getErrorMessage()
                    : "Bật tùy chọn stopOnFirstFailure hoặc bước nguồn trong API Chaining không trích xuất được biến cần thiết.";
            recommendation = "Kiểm tra và sửa lỗi ở các bước đứng trước trong Test Suite trước khi chạy lại bước này.";
        } else {
            Map<UUID, TestCaseEntity> map = tc != null ? Map.of(tc.getId(), tc) : Map.of();
            List<AiRunAnalysisResponse.Finding> findings = buildHeuristicFindings(List.of(result), map);
            AiRunAnalysisResponse.Finding f = findings.get(0);
            severity = f.getSeverity();
            issueType = f.getIssueType();
            plainSummary = buildPlainFailureSummary(issueType, endpoint, testType, result.getHttpStatus(), latency);
            rootCause = buildLocalizedRootCause(issueType, f.getRootCause(), result);
            recommendation = buildLocalizedRecommendation(issueType, f.getRecommendation());
        }

        String modelUsed = HEURISTIC_MODEL;
        if (isExternalLlmConfigured()) {
            try {
                JsonNode llmJson = invokeExternalLlmForResultExplanation(
                        testCaseName, testType, endpoint, status, result, assertionExplanations
                );
                if (llmJson != null && llmJson.isObject()) {
                    if (llmJson.hasNonNull("plainSummary") && !llmJson.get("plainSummary").asText().isBlank()) {
                        plainSummary = llmJson.get("plainSummary").asText();
                    }
                    if (llmJson.hasNonNull("rootCause") && !llmJson.get("rootCause").asText().isBlank()) {
                        rootCause = llmJson.get("rootCause").asText();
                    }
                    if (llmJson.hasNonNull("recommendation") && !llmJson.get("recommendation").asText().isBlank()) {
                        recommendation = llmJson.get("recommendation").asText();
                    }
                    modelUsed = aiModel;
                }
            } catch (Exception ex) {
                log.warn("External LLM result explanation failed, falling back to heuristic: {}", ex.getMessage());
            }
        }

        return AiResultExplanationResponse.builder()
                .testResultId(result.getId())
                .testRunId(result.getTestRunId())
                .testCaseName(testCaseName)
                .testType(testType)
                .endpoint(endpoint)
                .status(status)
                .severity(severity)
                .issueType(issueType)
                .plainSummary(plainSummary)
                .whatWasTested(whatWasTested)
                .rootCause(rootCause)
                .recommendation(recommendation)
                .assertionExplanations(assertionExplanations)
                .modelUsed(modelUsed)
                .analyzedAt(Instant.now())
                .build();
    }

    private String describeTestTypeIntent(String testType, String endpoint) {
        return switch (testType.toUpperCase()) {
            case "VALID" -> "Kiểm tra luồng chuẩn (Happy Path) của " + endpoint + " với dữ liệu hợp lệ đúng theo đặc tả OpenAPI.";
            case "BOUNDARY" -> "Kiểm tra giá trị biên (nhỏ hơn min, lớn hơn max hoặc độ dài sát ngưỡng) để chắc chắn API chặn đúng dữ liệu vượt biên.";
            case "NEGATIVE" -> "Kiểm tra khả năng từ chối dữ liệu sai nghiệp vụ / sai định dạng / ID không tồn tại của " + endpoint + ".";
            case "MISSING_REQUIRED" -> "Cố tình bỏ trống trường bắt buộc để kiểm tra API có trả 400 thay vì sập server (500) hay không.";
            case "TYPE_ERROR" -> "Gửi sai kiểu dữ liệu (ví dụ gửi chữ vào trường số) để kiểm tra khả năng ép kiểu và validate của API.";
            case "AUTH" -> "Kiểm tra bảo mật xác thực: gọi " + endpoint + " khi thiếu token hoặc token sai phải bị từ chối (401/403).";
            default -> "Thực thi yêu cầu tới " + endpoint + " và đối chiếu phản hồi thực tế với các quy tắc Assertion.";
        };
    }

    private List<String> explainAssertions(JsonNode details) {
        List<String> lines = new ArrayList<>();
        if (details == null || !details.isArray()) {
            return lines;
        }
        for (JsonNode item : details) {
            boolean passed = item.path("passed").asBoolean(false);
            String type = item.path("type").asText("ASSERTION").toUpperCase();
            String expected = item.has("expected") && !item.get("expected").isNull() ? item.get("expected").toString() : "—";
            String actual = item.has("actual") && !item.get("actual").isNull() ? item.get("actual").toString() : "—";
            String msg = item.path("message").asText("");
            String icon = passed ? "✓ Đạt" : "✗ Sai";
            String desc = switch (type) {
                case "STATUS_CODE" -> String.format("[%s] Mã HTTP: kỳ vọng %s, thực tế nhận %s.", icon, expected, actual);
                case "RESPONSE_TIME" -> String.format("[%s] Tốc độ phản hồi: yêu cầu <= %s ms, thực tế %s ms.", icon, expected, actual);
                case "HEADER" -> String.format("[%s] HTTP Header: %s (kỳ vọng %s, thực tế %s).", icon, msg.isBlank() ? "đối chiếu tiêu đề" : msg, expected, actual);
                case "JSON_PATH" -> String.format("[%s] Trường JSON (JSONPath): %s (kỳ vọng %s, thực tế %s).", icon, msg.isBlank() ? "đối chiếu giá trị" : msg, expected, actual);
                case "JSON_SCHEMA" -> passed
                        ? "[✓ Đạt] Cấu trúc JSON Schema: phản hồi khớp 100% lược đồ OpenAPI Draft-7."
                        : "[✗ Sai] Cấu trúc JSON Schema: phản hồi bị lệch tên trường, thiếu trường bắt buộc hoặc sai kiểu dữ liệu (" + truncate(msg, 180) + ").";
                default -> String.format("[%s] %s: %s (kỳ vọng %s, thực tế %s).", icon, type, msg, expected, actual);
            };
            lines.add(desc);
        }
        return lines;
    }

    private String buildPlainFailureSummary(String issueType, String endpoint, String testType, Integer httpStatus, long latency) {
        String code = httpStatus != null ? "HTTP " + httpStatus : "không nhận được phản hồi";
        return switch (issueType) {
            case "SERVER_CRASH_5XX" -> String.format("Lỗi NGHIÊM TRỌNG (Sập Server): API %s trả về %s khi chạy test %s (%d ms).", endpoint, code, testType, latency);
            case "BROKEN_AUTHENTICATION" -> String.format("Lỗ hổng BẢO MẬT: API %s đáng lẽ phải chặn truy cập trái phép (401/403) nhưng lại cho qua với %s.", endpoint, code);
            case "SCHEMA_CONTRACT_DRIFT" -> String.format("Lệch hợp đồng API (Schema Drift): API %s trả %s nhưng cấu trúc JSON không khớp đặc tả OpenAPI.", endpoint, code);
            case "MISSING_INPUT_VALIDATION" -> String.format("Thiếu kiểm tra dữ liệu đầu vào: API %s lại chấp nhận dữ liệu xấu (%s) và trả %s thay vì báo lỗi 400.", endpoint, testType, code);
            case "EXECUTION_ERROR" -> String.format("Không thể gửi yêu cầu tới %s do lỗi mạng, hết thời gian chờ hoặc thiếu biến môi trường {{...}}.", endpoint);
            default -> String.format("Ca kiểm thử THẤT BẠI tại %s: nhận %s (%d ms), có tiêu chí Assertion không khớp kỳ vọng.", endpoint, code, latency);
        };
    }

    private String buildLocalizedRootCause(String issueType, String fallbackRootCause, TestResultEntity result) {
        return switch (issueType) {
            case "SERVER_CRASH_5XX" -> "Máy chủ đích gặp ngoại lệ chưa được xử lý (ví dụ NullPointerException khi thiếu trường bắt buộc) nên ném lỗi 5xx. Chi tiết: " + (result.getErrorMessage() != null ? result.getErrorMessage() : fallbackRootCause);
            case "BROKEN_AUTHENTICATION" -> "Route này chưa gắn bộ lọc xác thực hoặc bỏ sót kiểm tra JWT/API Key trước khi chạy logic xử lý.";
            case "SCHEMA_CONTRACT_DRIFT" -> "JSON trả về từ API bị đổi tên trường, thiếu trường required hoặc sai kiểu dữ liệu (ví dụ trả chuỗi thay vì số) so với file OpenAPI.";
            case "MISSING_INPUT_VALIDATION" -> "Controller/DTO của API đích chưa bật ràng buộc kiểm tra đầu vào (@Valid, @Min, @Max, @NotBlank, @Email) nên dữ liệu không hợp lệ vẫn lọt qua.";
            case "EXECUTION_ERROR" -> "Worker không thể hoàn tất HTTP request. Chi tiết: " + (result.getErrorMessage() != null ? result.getErrorMessage() : "Kiểm tra lại baseUrl môi trường hoặc biến {{...}} chưa được khai báo.");
            default -> fallbackRootCause;
        };
    }

    private String buildLocalizedRecommendation(String issueType, String fallbackRecommendation) {
        return switch (issueType) {
            case "SERVER_CRASH_5XX" -> "Thêm @Valid + Bean Validation (@NotNull, @NotBlank) cho Request DTO và cấu hình @RestControllerAdvice để bắt lỗi trả về HTTP 400 thay vì 500.";
            case "BROKEN_AUTHENTICATION" -> "Kiểm tra cấu hình Spring Security / Auth Middleware trên endpoint này và đảm bảo từ chối bằng HTTP 401/403 khi thiếu hoặc sai token.";
            case "SCHEMA_CONTRACT_DRIFT" -> "Đối chiếu Response DTO của Backend với file OpenAPI: đồng bộ lại tên trường và kiểu dữ liệu JSON (hoặc cập nhật lại spec OpenAPI nếu API đã chủ động thay đổi).";
            case "MISSING_INPUT_VALIDATION" -> "Bổ sung annotation kiểm tra (@Min, @Max, @Size, @Email, @NotNull) trên DTO đầu vào và gắn @Valid ở tham số Controller để trả HTTP 400.";
            case "EXECUTION_ERROR" -> "Kiểm tra Environment Base URL có đang hoạt động không, và kiểm tra mọi biến {{ten_bien}} đã có trong Environment Variables hoặc đã trích xuất thành công ở bước trước.";
            default -> fallbackRecommendation;
        };
    }

    private JsonNode invokeExternalLlmForResultExplanation(
            String testCaseName,
            String testType,
            String endpoint,
            String status,
            TestResultEntity result,
            List<String> assertionExplanations
    ) throws Exception {
        String systemPrompt = "You are a helpful API QA assistant. Explain a single API test execution result in clear Vietnamese for developers and testers. "
                + "Return ONLY a valid JSON object with keys: plainSummary (string, 1-2 sentences), rootCause (string), recommendation (string).";
        String userPrompt = "TestCase: " + testCaseName
                + "\nType: " + testType
                + "\nEndpoint: " + endpoint
                + "\nStatus: " + status
                + "\nHTTP Status: " + result.getHttpStatus()
                + "\nLatency(ms): " + result.getResponseTimeMs()
                + "\nError: " + result.getErrorMessage()
                + "\nAssertions: " + assertionExplanations
                + "\nRequest: " + truncate(String.valueOf(result.getRequestSent()), 1200)
                + "\nResponse: " + truncate(String.valueOf(result.getResponseReceived()), 1200);
        String content = callOpenAiCompatibleChat(systemPrompt, userPrompt);
        return objectMapper.readTree(stripCodeFence(content));
    }

    private boolean isExternalLlmConfigured() {
        return aiApiKey != null && !aiApiKey.isBlank() && aiApiUrl != null && !aiApiUrl.isBlank();
    }

    private UUID resolveProjectId(AiSuggestionEntity suggestion) {
        if (suggestion.getProjectId() != null) {
            return suggestion.getProjectId();
        }
        ApiOperationEntity op = apiOperationRepository.findById(suggestion.getOperationId())
                .orElseThrow(() -> new ResourceNotFoundException("Operation not found for suggestion"));
        ApiSpecEntity spec = apiSpecRepository.findById(op.getSpecId())
                .orElseThrow(() -> new ResourceNotFoundException("API Spec not found for suggestion"));
        return spec.getProjectId();
    }

    private List<CandidateSuggestion> generateHeuristicSuggestions(
            ApiOperationEntity operation,
            String promptContext,
            int maxSuggestions
    ) {
        List<CandidateSuggestion> list = new ArrayList<>();
        String method = operation.getMethod().toUpperCase();
        String path = operation.getPath();
        JsonNode reqSchema = operation.getRequestSchema();
        boolean hasBody = reqSchema != null && reqSchema.isObject() && reqSchema.has("properties");
        boolean requiresAuth = operation.getSecurity() != null && operation.getSecurity().isArray() && !operation.getSecurity().isEmpty();

        // 1. SLA Performance & Content-Type Contract check
        ObjectNode slaRequest = buildBaseRequest(operation, reqSchema, requiresAuth);
        ArrayNode slaAssertions = objectMapper.createArrayNode();
        slaAssertions.addObject().put("id", "ai-status").put("type", "STATUS_CODE").put("expected", expectedSuccessStatus(operation));
        slaAssertions.addObject().put("id", "ai-latency").put("type", "RESPONSE_TIME").put("operator", "LESS_THAN").put("expected", 1500);
        slaAssertions.addObject().put("id", "ai-content-type").put("type", "HEADER")
                .put("headerName", "Content-Type").put("operator", "CONTAINS").put("expected", "application/json");
        list.add(new CandidateSuggestion(
                buildSuggestedCase(
                        "[AI] " + method + " " + path + " - Latency SLA (<1500ms) & JSON Header Contract",
                        "VALID",
                        slaRequest,
                        slaAssertions
                ),
                "Verifies the happy-path endpoint stays within 1500ms SLA and declares an application/json Content-Type header."
        ));

        // 2. Security / Injection Robustness on String Payload Fields
        if (hasBody) {
            String stringField = findFirstPropertyOfType(reqSchema, "string");
            if (stringField != null) {
                ObjectNode sqliReq = buildBaseRequest(operation, reqSchema, requiresAuth);
                ((ObjectNode) sqliReq.get("body")).put(stringField, "' OR '1'='1' -- <script>alert(1)</script>");
                ArrayNode sqliAssertions = objectMapper.createArrayNode();
                sqliAssertions.addObject().put("id", "ai-sqli-status").put("type", "STATUS_CODE").put("expected", 400);
                list.add(new CandidateSuggestion(
                        buildSuggestedCase(
                                "[AI] " + method + " " + path + " - Injection/XSS Payload on '" + stringField + "'",
                                "NEGATIVE",
                                sqliReq,
                                sqliAssertions
                        ),
                        "Tests input sanitization and validation resilience against SQL injection / XSS payloads in field '" + stringField + "'."
                ));
            }

            // 3. Negative Numeric / Zero Boundary Edge Case
            String numField = findFirstPropertyOfType(reqSchema, "integer");
            if (numField == null) {
                numField = findFirstPropertyOfType(reqSchema, "number");
            }
            if (numField != null) {
                ObjectNode negReq = buildBaseRequest(operation, reqSchema, requiresAuth);
                ((ObjectNode) negReq.get("body")).put(numField, -999999);
                ArrayNode negAssertions = objectMapper.createArrayNode();
                negAssertions.addObject().put("id", "ai-neg-status").put("type", "STATUS_CODE").put("expected", 400);
                list.add(new CandidateSuggestion(
                        buildSuggestedCase(
                                "[AI] " + method + " " + path + " - Extreme Negative Value on '" + numField + "'",
                                "BOUNDARY",
                                negReq,
                                negAssertions
                        ),
                        "Probes server-side domain validation with an extreme negative numeric value (-999999) on '" + numField + "' to detect missing @Min constraints."
                ));
            }

            // 4. Empty JSON Object Payload (all required fields omitted simultaneously)
            ObjectNode emptyBodyReq = buildBaseRequest(operation, reqSchema, requiresAuth);
            emptyBodyReq.set("body", objectMapper.createObjectNode());
            ArrayNode emptyAssertions = objectMapper.createArrayNode();
            emptyAssertions.addObject().put("id", "ai-empty-status").put("type", "STATUS_CODE").put("expected", 400);
            list.add(new CandidateSuggestion(
                    buildSuggestedCase(
                            "[AI] " + method + " " + path + " - Empty JSON Body (All Fields Missing)",
                            "MISSING_REQUIRED",
                            emptyBodyReq,
                            emptyAssertions
                    ),
                    "Sends an empty JSON object '{}' to uncover NullPointerExceptions (HTTP 500) when controllers omit @Valid or null checks."
            ));
        }

        // 5. Path Parameter Non-Existent Resource (404 check)
        Matcher pathMatcher = PATH_PARAM_PATTERN.matcher(path);
        if (pathMatcher.find()) {
            String paramName = pathMatcher.group(1);
            ObjectNode notFoundReq = buildBaseRequest(operation, reqSchema, requiresAuth);
            ((ObjectNode) notFoundReq.get("pathParams")).put(paramName, "99999999-9999-9999-9999-999999999999");
            ArrayNode notFoundAssertions = objectMapper.createArrayNode();
            notFoundAssertions.addObject().put("id", "ai-404-status").put("type", "STATUS_CODE").put("expected", 404);
            list.add(new CandidateSuggestion(
                    buildSuggestedCase(
                            "[AI] " + method + " " + path + " - Non-Existent Resource ID Returns 404",
                            "NEGATIVE",
                            notFoundReq,
                            notFoundAssertions
                    ),
                    "Verifies the endpoint returns HTTP 404 Not Found instead of 200 OK or 500 when targeting a non-existent '" + paramName + "'."
            ));
        }

        // 6. Invalid / Tampered Bearer Token (if secured)
        if (requiresAuth) {
            ObjectNode badAuthReq = buildBaseRequest(operation, reqSchema, false);
            ((ObjectNode) badAuthReq.get("headers")).put("Authorization", "Bearer invalid.tampered.jwt.token");
            ArrayNode authAssertions = objectMapper.createArrayNode();
            authAssertions.addObject().put("id", "ai-bad-auth-status").put("type", "STATUS_CODE").put("expected", 401);
            list.add(new CandidateSuggestion(
                    buildSuggestedCase(
                            "[AI] " + method + " " + path + " - Tampered Bearer Token Rejected (401)",
                            "AUTH",
                            badAuthReq,
                            authAssertions
                    ),
                    "Validates JWT signature verification and authentication enforcement by sending a malformed Bearer token."
            ));
        }

        if (!promptContext.isEmpty() && list.size() < maxSuggestions) {
            ObjectNode ctxReq = buildBaseRequest(operation, reqSchema, requiresAuth);
            ArrayNode ctxAssertions = objectMapper.createArrayNode();
            ctxAssertions.addObject().put("id", "ai-ctx-status").put("type", "STATUS_CODE").put("expected", expectedSuccessStatus(operation));
            list.add(new CandidateSuggestion(
                    buildSuggestedCase(
                            "[AI] " + method + " " + path + " - Custom Scenario (" + truncate(promptContext, 60) + ")",
                            "VALID",
                            ctxReq,
                            ctxAssertions
                    ),
                    "Tailored check derived from reviewer prompt context: " + promptContext
            ));
        }

        return list.size() > maxSuggestions ? list.subList(0, maxSuggestions) : list;
    }

    private ObjectNode buildBaseRequest(ApiOperationEntity operation, JsonNode reqSchema, boolean includeAuth) {
        ObjectNode req = objectMapper.createObjectNode();
        req.put("method", operation.getMethod().toUpperCase());
        req.put("path", operation.getPath());

        ObjectNode headers = req.putObject("headers");
        ObjectNode pathParams = req.putObject("pathParams");
        req.putObject("queryParams");

        Matcher matcher = PATH_PARAM_PATTERN.matcher(operation.getPath());
        while (matcher.find()) {
            String paramName = matcher.group(1);
            pathParams.put(paramName, resolvePathParamDefault(operation.getParameters(), paramName));
        }

        if (reqSchema != null && reqSchema.isObject() && reqSchema.has("properties")) {
            headers.put("Content-Type", operation.getRequestMediaType() != null ? operation.getRequestMediaType() : "application/json");
            ObjectNode body = req.putObject("body");
            Iterator<Map.Entry<String, JsonNode>> fields = reqSchema.get("properties").fields();
            while (fields.hasNext()) {
                Map.Entry<String, JsonNode> entry = fields.next();
                String fieldName = entry.getKey();
                JsonNode prop = entry.getValue();
                putSamplePropertyValue(body, fieldName, prop);
            }
        }

        if (includeAuth) {
            headers.put("Authorization", "Bearer {{auth_token}}");
        }
        return req;
    }

    private String resolvePathParamDefault(JsonNode parameters, String paramName) {
        if (parameters != null && parameters.isArray()) {
            for (JsonNode p : parameters) {
                if (paramName.equals(p.path("name").asText())) {
                    JsonNode schema = p.path("schema");
                    if (schema.hasNonNull("default")) {
                        return schema.get("default").asText();
                    }
                    if (schema.hasNonNull("example")) {
                        return schema.get("example").asText();
                    }
                    if ("uuid".equals(schema.path("format").asText())) {
                        return "11111111-1111-1111-1111-111111111111";
                    }
                    if ("integer".equals(schema.path("type").asText())) {
                        return "1";
                    }
                }
            }
        }
        return "11111111-1111-1111-1111-111111111111";
    }

    private void putSamplePropertyValue(ObjectNode body, String fieldName, JsonNode prop) {
        if (prop.hasNonNull("example")) {
            body.set(fieldName, prop.get("example").deepCopy());
            return;
        }
        if (prop.has("enum") && prop.get("enum").isArray() && !prop.get("enum").isEmpty()) {
            body.set(fieldName, prop.get("enum").get(0).deepCopy());
            return;
        }
        String type = prop.path("type").asText("string");
        String format = prop.path("format").asText("");
        switch (type) {
            case "integer" -> body.put(fieldName, prop.has("minimum") ? prop.get("minimum").asInt(1) : 1);
            case "number" -> body.put(fieldName, prop.has("minimum") ? prop.get("minimum").asDouble(1.0) : 10.5);
            case "boolean" -> body.put(fieldName, true);
            case "array" -> body.putArray(fieldName);
            case "object" -> body.putObject(fieldName);
            default -> {
                if ("email".equals(format)) {
                    body.put(fieldName, "ai.tester@example.com");
                } else if ("uuid".equals(format)) {
                    body.put(fieldName, "11111111-1111-1111-1111-111111111111");
                } else {
                    int minLen = prop.path("minLength").asInt(3);
                    String base = "ai_sample";
                    while (base.length() < minLen) {
                        base = base + "_x";
                    }
                    body.put(fieldName, base);
                }
            }
        }
    }

    private String findFirstPropertyOfType(JsonNode reqSchema, String targetType) {
        if (reqSchema == null || !reqSchema.has("properties")) {
            return null;
        }
        Iterator<Map.Entry<String, JsonNode>> fields = reqSchema.get("properties").fields();
        while (fields.hasNext()) {
            Map.Entry<String, JsonNode> entry = fields.next();
            if (targetType.equals(entry.getValue().path("type").asText())) {
                return entry.getKey();
            }
        }
        return null;
    }

    private int expectedSuccessStatus(ApiOperationEntity operation) {
        JsonNode responses = operation.getResponsesSchema();
        if (responses != null && responses.isObject()) {
            int best = 300;
            Iterator<String> names = responses.fieldNames();
            while (names.hasNext()) {
                String code = names.next();
                if (code.matches("2[0-9]{2}")) {
                    best = Math.min(best, Integer.parseInt(code));
                }
            }
            if (best < 300) {
                return best;
            }
        }
        return "POST".equalsIgnoreCase(operation.getMethod()) ? 201 : 200;
    }

    private ObjectNode buildSuggestedCase(String name, String testType, ObjectNode requestTemplate, ArrayNode assertions) {
        ObjectNode root = objectMapper.createObjectNode();
        root.put("name", name);
        root.put("testType", testType);
        root.set("requestTemplate", requestTemplate);
        root.set("assertionRules", assertions);
        root.putArray("extractionRules");
        return root;
    }

    private List<AiRunAnalysisResponse.Finding> buildHeuristicFindings(
            List<TestResultEntity> failedResults,
            Map<UUID, TestCaseEntity> casesById
    ) {
        Map<String, AiRunAnalysisResponse.Finding> deduped = new LinkedHashMap<>();
        for (TestResultEntity r : failedResults) {
            TestCaseEntity tc = r.getTestCaseId() != null ? casesById.get(r.getTestCaseId()) : null;
            String endpoint = resolveEndpoint(r, tc);
            String testType = tc != null && tc.getTestType() != null ? tc.getTestType() : "UNKNOWN";

            String issueType;
            String severity;
            String rootCause;
            String recommendation;

            if ("ERROR".equalsIgnoreCase(r.getStatus())) {
                issueType = "EXECUTION_ERROR";
                severity = "HIGH";
                rootCause = r.getErrorMessage() != null
                        ? "Execution could not complete: " + r.getErrorMessage()
                        : "Request failed due to unresolved runtime variable, network timeout, or connection error.";
                recommendation = "Verify Environment baseUrl reachability and ensure all {{variable}} placeholders (e.g., auth_token) are defined in Environment Variables.";
            } else if (r.getHttpStatus() != null && r.getHttpStatus() >= 500) {
                issueType = "SERVER_CRASH_5XX";
                severity = "CRITICAL";
                rootCause = "Endpoint returned HTTP " + r.getHttpStatus() + " during " + testType
                        + " test, indicating an unhandled server exception (e.g. NullPointerException when required fields are omitted).";
                recommendation = "Add @Valid / Bean Validation annotations (@NotNull, @NotBlank) and a global @RestControllerAdvice exception handler returning HTTP 400.";
            } else if ("AUTH".equalsIgnoreCase(testType) && r.getHttpStatus() != null && r.getHttpStatus() < 400) {
                issueType = "BROKEN_AUTHENTICATION";
                severity = "CRITICAL";
                rootCause = "Security-protected endpoint returned HTTP " + r.getHttpStatus()
                        + " without valid credentials instead of rejecting with HTTP 401/403.";
                recommendation = "Enforce authentication middleware / Spring Security filter on this route and verify JWT/API-key validation before executing handler logic.";
            } else if (hasFailedAssertionType(r.getAssertionDetails(), "JSON_SCHEMA")) {
                issueType = "SCHEMA_CONTRACT_DRIFT";
                severity = "HIGH";
                rootCause = "Response JSON violated the OpenAPI Draft-7 schema contract (mismatched field names, missing required fields, or wrong data types).";
                recommendation = "Align controller response DTO serialization with the OpenAPI specification or regenerate the OpenAPI contract.";
            } else if (r.getHttpStatus() != null && r.getHttpStatus() >= 200 && r.getHttpStatus() < 300
                    && ("BOUNDARY".equalsIgnoreCase(testType) || "NEGATIVE".equalsIgnoreCase(testType)
                    || "MISSING_REQUIRED".equalsIgnoreCase(testType) || "TYPE_ERROR".equalsIgnoreCase(testType))) {
                issueType = "MISSING_INPUT_VALIDATION";
                severity = "HIGH";
                rootCause = "Endpoint accepted invalid " + testType + " input and returned HTTP " + r.getHttpStatus()
                        + " instead of rejecting with HTTP 400/422.";
                recommendation = "Enforce schema constraints (@Min, @Max, @Size, @Email, @NotNull) on request DTOs and enable @Valid on controller parameters.";
            } else {
                issueType = "ASSERTION_MISMATCH";
                severity = "MEDIUM";
                rootCause = r.getErrorMessage() != null ? r.getErrorMessage() : "Response did not match expected status/assertion rules.";
                recommendation = "Inspect the Request/Response Diff in Test Run Detail to reconcile expected status codes or business logic.";
            }

            String key = endpoint + "|" + issueType;
            deduped.putIfAbsent(key, AiRunAnalysisResponse.Finding.builder()
                    .endpoint(endpoint)
                    .issueType(issueType)
                    .severity(severity)
                    .rootCause(rootCause)
                    .recommendation(recommendation)
                    .build());
        }
        return new ArrayList<>(deduped.values());
    }

    private boolean hasFailedAssertionType(JsonNode details, String targetType) {
        if (details == null || !details.isArray()) {
            return false;
        }
        for (JsonNode item : details) {
            if (targetType.equalsIgnoreCase(item.path("type").asText()) && !item.path("passed").asBoolean(true)) {
                return true;
            }
        }
        return false;
    }

    private String resolveEndpoint(TestResultEntity r, TestCaseEntity tc) {
        if (tc != null && tc.getRequestTemplate() != null) {
            String m = tc.getRequestTemplate().path("method").asText("UNKNOWN");
            String p = tc.getRequestTemplate().path("path").asText("/");
            return m + " " + p;
        }
        if (r.getRequestSent() != null) {
            return r.getRequestSent().path("method").asText("UNKNOWN") + " " + r.getRequestSent().path("url").asText("/");
        }
        return "UNKNOWN ENDPOINT";
    }

    private String computeOverallSeverity(List<AiRunAnalysisResponse.Finding> findings) {
        boolean hasCritical = findings.stream().anyMatch(f -> "CRITICAL".equals(f.getSeverity()));
        if (hasCritical) return "CRITICAL";
        boolean hasHigh = findings.stream().anyMatch(f -> "HIGH".equals(f.getSeverity()));
        if (hasHigh) return "HIGH";
        return findings.isEmpty() ? "HEALTHY" : "MEDIUM";
    }

    private String buildRunSummary(int total, int passed, int failed, List<AiRunAnalysisResponse.Finding> findings) {
        long critical = findings.stream().filter(f -> "CRITICAL".equals(f.getSeverity())).count();
        long high = findings.stream().filter(f -> "HIGH".equals(f.getSeverity())).count();
        return String.format(
                "Analyzed %d test executions (%d passed, %d failed/error). Identified %d distinct defect pattern(s) (%d CRITICAL, %d HIGH). Prioritize fixing server 5xx crashes, broken authentication checks, and OpenAPI schema/validation mismatches.",
                total, passed, failed, findings.size(), critical, high
        );
    }

    private List<CandidateSuggestion> invokeExternalLlmForSuggestions(
            ApiOperationEntity operation,
            String promptContext,
            int maxSuggestions
    ) throws Exception {
        String systemPrompt = "You are an API QA engineer. Return ONLY a JSON array of up to " + maxSuggestions
                + " objects, each with keys: rationale (string), suggestedCase (object with name, testType in [VALID,BOUNDARY,NEGATIVE,MISSING_REQUIRED,TYPE_ERROR,AUTH], "
                + "requestTemplate {method,path,headers,pathParams,queryParams,body}, assertionRules [{id,type,expected,operator,headerName,jsonPath}], extractionRules []).";
        String userPrompt = "OpenAPI operation: " + operation.getMethod() + " " + operation.getPath()
                + "\nSummary: " + operation.getSummary()
                + "\nParameters: " + operation.getParameters()
                + "\nRequestSchema: " + operation.getRequestSchema()
                + "\nResponsesSchema: " + operation.getResponsesSchema()
                + "\nSecurity: " + operation.getSecurity()
                + (promptContext.isEmpty() ? "" : "\nAdditional context: " + promptContext);

        String content = callOpenAiCompatibleChat(systemPrompt, userPrompt);
        String cleaned = stripCodeFence(content);
        JsonNode parsed = objectMapper.readTree(cleaned);
        if (!parsed.isArray()) {
            return List.of();
        }
        List<CandidateSuggestion> results = new ArrayList<>();
        for (JsonNode item : parsed) {
            JsonNode sc = item.get("suggestedCase");
            if (sc != null && sc.isObject() && sc.has("requestTemplate") && sc.has("assertionRules")) {
                results.add(new CandidateSuggestion(sc, item.path("rationale").asText("Suggested by LLM")));
            }
        }
        return results;
    }

    private String invokeExternalLlmForSummary(
            int total,
            int passed,
            int failed,
            List<AiRunAnalysisResponse.Finding> findings
    ) throws Exception {
        String systemPrompt = "You are a senior QA architect. Write a concise 2-3 sentence executive summary of REST API test failures and prioritized remediation advice.";
        String userPrompt = "Total=" + total + ", Passed=" + passed + ", Failed=" + failed
                + "\nFindings JSON: " + objectMapper.writeValueAsString(findings);
        return callOpenAiCompatibleChat(systemPrompt, userPrompt);
    }

    private String callOpenAiCompatibleChat(String systemPrompt, String userPrompt) throws Exception {
        ObjectNode body = objectMapper.createObjectNode();
        body.put("model", aiModel);
        body.put("temperature", 0.2);
        ArrayNode messages = body.putArray("messages");
        messages.addObject().put("role", "system").put("content", systemPrompt);
        messages.addObject().put("role", "user").put("content", userPrompt);

        HttpRequest httpReq = HttpRequest.newBuilder()
                .uri(URI.create(aiApiUrl))
                .timeout(Duration.ofSeconds(25))
                .header("Content-Type", "application/json")
                .header("Authorization", "Bearer " + aiApiKey)
                .POST(HttpRequest.BodyPublishers.ofString(objectMapper.writeValueAsString(body)))
                .build();

        HttpResponse<String> resp = httpClient.send(httpReq, HttpResponse.BodyHandlers.ofString());
        if (resp.statusCode() < 200 || resp.statusCode() >= 300) {
            throw new IllegalStateException("LLM API returned HTTP " + resp.statusCode());
        }
        JsonNode root = objectMapper.readTree(resp.body());
        return root.path("choices").path(0).path("message").path("content").asText("");
    }

    private String stripCodeFence(String text) {
        String trimmed = text == null ? "" : text.trim();
        if (trimmed.startsWith("```")) {
            int firstNewline = trimmed.indexOf('\n');
            if (firstNewline > 0) {
                trimmed = trimmed.substring(firstNewline + 1);
            }
            if (trimmed.endsWith("```")) {
                trimmed = trimmed.substring(0, trimmed.length() - 3);
            }
        }
        return trimmed.trim();
    }

    private String truncate(String value, int maxLen) {
        return value.length() <= maxLen ? value : value.substring(0, maxLen) + "...";
    }

    private AiSuggestionResponse toResponse(AiSuggestionEntity entity, ApiOperationEntity op) {
        return AiSuggestionResponse.builder()
                .id(entity.getId())
                .projectId(entity.getProjectId())
                .operationId(entity.getOperationId())
                .operationMethod(op != null ? op.getMethod() : null)
                .operationPath(op != null ? op.getPath() : null)
                .modelName(entity.getModelName())
                .promptContext(entity.getPromptContext())
                .rationale(entity.getRationale())
                .suggestedCase(entity.getSuggestedCase())
                .status(entity.getStatus())
                .reviewedBy(entity.getReviewedBy())
                .reviewedAt(entity.getReviewedAt())
                .createdAt(entity.getCreatedAt())
                .build();
    }

    private record CandidateSuggestion(JsonNode suggestedCase, String rationale) {
    }
}
