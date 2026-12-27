package com.platform.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.platform.dto.ai.AiRunAnalysisResponse;
import com.platform.dto.ai.AiSuggestionResponse;
import com.platform.dto.ai.ApproveAiSuggestionRequest;
import com.platform.dto.ai.GenerateAiSuggestionsRequest;
import com.platform.dto.testcase.TestCaseDto;
import com.platform.entity.AiSuggestionEntity;
import com.platform.entity.ApiOperationEntity;
import com.platform.entity.ApiSpecEntity;
import com.platform.entity.ProjectEntity;
import com.platform.entity.TestCaseEntity;
import com.platform.entity.TestResultEntity;
import com.platform.entity.TestRunEntity;
import com.platform.entity.TestSuiteEntity;
import com.platform.exception.BadRequestException;
import com.platform.repository.AiSuggestionRepository;
import com.platform.repository.ApiOperationRepository;
import com.platform.repository.ApiSpecRepository;
import com.platform.repository.TestCaseRepository;
import com.platform.repository.TestResultRepository;
import com.platform.repository.TestRunRepository;
import com.platform.repository.TestSuiteTestCaseRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AiAssistantServiceTest {

    @Mock
    private AiSuggestionRepository aiSuggestionRepository;
    @Mock
    private ApiOperationRepository apiOperationRepository;
    @Mock
    private ApiSpecRepository apiSpecRepository;
    @Mock
    private TestCaseRepository testCaseRepository;
    @Mock
    private TestSuiteTestCaseRepository suiteTestCaseRepository;
    @Mock
    private TestRunRepository testRunRepository;
    @Mock
    private TestResultRepository testResultRepository;
    @Mock
    private ProjectService projectService;
    @Mock
    private TestSuiteService testSuiteService;
    @Mock
    private TestRunService testRunService;

    private final ObjectMapper objectMapper = new ObjectMapper();
    private AiAssistantService aiAssistantService;

    private UUID userId;
    private UUID projectId;
    private UUID specId;
    private UUID operationId;

    @BeforeEach
    void setUp() {
        aiAssistantService = new AiAssistantService(
                aiSuggestionRepository,
                apiOperationRepository,
                apiSpecRepository,
                testCaseRepository,
                suiteTestCaseRepository,
                testRunRepository,
                testResultRepository,
                projectService,
                testSuiteService,
                testRunService,
                objectMapper
        );
        userId = UUID.randomUUID();
        projectId = UUID.randomUUID();
        specId = UUID.randomUUID();
        operationId = UUID.randomUUID();
    }

    @Test
    void generateSuggestions_createsPendingSuggestionsFromOpenApiSchema() throws Exception {
        ObjectNode reqSchema = (ObjectNode) objectMapper.readTree("""
                {
                  "type": "object",
                  "required": ["name", "price"],
                  "properties": {
                    "name": { "type": "string", "minLength": 2 },
                    "price": { "type": "number", "minimum": 1 }
                  }
                }
                """);
        ApiOperationEntity op = ApiOperationEntity.builder()
                .id(operationId)
                .specId(specId)
                .method("POST")
                .path("/api/v1/products")
                .requestSchema(reqSchema)
                .build();
        ApiSpecEntity spec = ApiSpecEntity.builder().id(specId).projectId(projectId).title("Store").build();

        when(apiOperationRepository.findById(operationId)).thenReturn(Optional.of(op));
        when(apiSpecRepository.findById(specId)).thenReturn(Optional.of(spec));
        when(projectService.getAccessibleProject(projectId, userId)).thenReturn(ProjectEntity.builder().id(projectId).build());
        when(aiSuggestionRepository.save(any(AiSuggestionEntity.class))).thenAnswer(inv -> {
            AiSuggestionEntity e = inv.getArgument(0);
            e.setId(UUID.randomUUID());
            return e;
        });

        List<AiSuggestionResponse> responses = aiAssistantService.generateSuggestions(
                operationId,
                GenerateAiSuggestionsRequest.builder().promptContext("Check price validation").maxSuggestions(4).build(),
                userId
        );

        assertEquals(4, responses.size());
        assertTrue(responses.stream().allMatch(r -> "PENDING".equals(r.getStatus())));
        assertTrue(responses.stream().allMatch(r -> r.getSuggestedCase().has("requestTemplate")));
        assertTrue(responses.stream().allMatch(r -> r.getSuggestedCase().get("assertionRules").isArray()));
    }

    @Test
    void approveSuggestion_createsTestCaseAndLinksToSuite() throws Exception {
        UUID suggestionId = UUID.randomUUID();
        UUID suiteId = UUID.randomUUID();
        ObjectNode suggestedCase = (ObjectNode) objectMapper.readTree("""
                {
                  "name": "[AI] Negative price test",
                  "testType": "BOUNDARY",
                  "requestTemplate": {
                    "method": "POST",
                    "path": "/api/v1/products",
                    "headers": { "Content-Type": "application/json" },
                    "pathParams": {},
                    "queryParams": {},
                    "body": { "name": "item", "price": -10 }
                  },
                  "assertionRules": [
                    { "id": "ai-status", "type": "STATUS_CODE", "expected": 400 }
                  ],
                  "extractionRules": []
                }
                """);

        AiSuggestionEntity suggestion = AiSuggestionEntity.builder()
                .id(suggestionId)
                .projectId(projectId)
                .operationId(operationId)
                .suggestedCase(suggestedCase)
                .status("PENDING")
                .build();

        when(aiSuggestionRepository.findById(suggestionId)).thenReturn(Optional.of(suggestion));
        when(projectService.getAccessibleProject(projectId, userId)).thenReturn(ProjectEntity.builder().id(projectId).build());
        when(testSuiteService.getAccessibleSuite(suiteId, userId))
                .thenReturn(TestSuiteEntity.builder().id(suiteId).projectId(projectId).build());
        when(suiteTestCaseRepository.countBySuiteId(suiteId)).thenReturn(2L);
        when(testCaseRepository.save(any(TestCaseEntity.class))).thenAnswer(inv -> {
            TestCaseEntity tc = inv.getArgument(0);
            tc.setId(UUID.randomUUID());
            return tc;
        });

        TestCaseDto created = aiAssistantService.approveSuggestion(
                suggestionId,
                ApproveAiSuggestionRequest.builder().suiteId(suiteId).build(),
                userId
        );

        assertNotNull(created.getId());
        assertEquals("BOUNDARY", created.getTestType());
        assertEquals("APPROVED", suggestion.getStatus());
        assertEquals(userId, suggestion.getReviewedBy());
        verify(suiteTestCaseRepository).save(any());
        verify(aiSuggestionRepository).save(suggestion);
    }

    @Test
    void approveSuggestion_rejectsAlreadyReviewedSuggestion() {
        UUID suggestionId = UUID.randomUUID();
        AiSuggestionEntity suggestion = AiSuggestionEntity.builder()
                .id(suggestionId)
                .projectId(projectId)
                .operationId(operationId)
                .status("REJECTED")
                .build();

        when(aiSuggestionRepository.findById(suggestionId)).thenReturn(Optional.of(suggestion));
        when(projectService.getAccessibleProject(projectId, userId)).thenReturn(ProjectEntity.builder().id(projectId).build());

        assertThrows(BadRequestException.class,
                () -> aiAssistantService.approveSuggestion(suggestionId, null, userId));
    }

    @Test
    void analyzeTestRun_identifiesCritical5xxAndAuthDefects() throws Exception {
        UUID runId = UUID.randomUUID();
        UUID tc1Id = UUID.randomUUID();
        UUID tc2Id = UUID.randomUUID();

        TestRunEntity run = TestRunEntity.builder().id(runId).projectId(projectId).status("FAILED").build();
        TestCaseEntity tc1 = TestCaseEntity.builder()
                .id(tc1Id)
                .testType("MISSING_REQUIRED")
                .requestTemplate(objectMapper.readTree("{\"method\":\"POST\",\"path\":\"/api/v1/orders\"}"))
                .build();
        TestCaseEntity tc2 = TestCaseEntity.builder()
                .id(tc2Id)
                .testType("AUTH")
                .requestTemplate(objectMapper.readTree("{\"method\":\"GET\",\"path\":\"/api/v1/orders/admin\"}"))
                .build();

        TestResultEntity r1 = TestResultEntity.builder()
                .testRunId(runId)
                .testCaseId(tc1Id)
                .status("FAILED")
                .httpStatus(500)
                .errorMessage("Expected 400 but got 500")
                .build();
        TestResultEntity r2 = TestResultEntity.builder()
                .testRunId(runId)
                .testCaseId(tc2Id)
                .status("FAILED")
                .httpStatus(200)
                .errorMessage("Expected 401 but got 200")
                .build();

        when(testRunRepository.findById(runId)).thenReturn(Optional.of(run));
        when(projectService.getAccessibleProject(projectId, userId)).thenReturn(ProjectEntity.builder().id(projectId).build());
        when(testResultRepository.findByTestRunIdOrderByCreatedAtAsc(runId)).thenReturn(List.of(r1, r2));
        when(testCaseRepository.findAllById(any())).thenReturn(List.of(tc1, tc2));

        AiRunAnalysisResponse analysis = aiAssistantService.analyzeTestRun(runId, userId);

        assertEquals("CRITICAL", analysis.getOverallSeverity());
        assertEquals(2, analysis.getFailedTests());
        assertFalse(analysis.getFindings().isEmpty());
        assertTrue(analysis.getFindings().stream().anyMatch(f -> "SERVER_CRASH_5XX".equals(f.getIssueType())));
        assertTrue(analysis.getFindings().stream().anyMatch(f -> "BROKEN_AUTHENTICATION".equals(f.getIssueType())));
        assertTrue(analysis.getSummary().contains("Đã phân tích"));
        assertTrue(analysis.getFindings().stream().allMatch(f -> f.getRootCause().contains("HTTP") && !f.getRecommendation().isBlank()));
    }

    @Test
    void explainTestResult_explainsFailedSchemaDriftClearly() throws Exception {
        UUID runId = UUID.randomUUID();
        UUID resultId = UUID.randomUUID();
        UUID tcId = UUID.randomUUID();

        TestRunEntity run = TestRunEntity.builder().id(runId).projectId(projectId).status("FAILED").build();
        TestCaseEntity tc = TestCaseEntity.builder()
                .id(tcId)
                .name("[VALID] GET /api/v1/products/{id}")
                .testType("VALID")
                .requestTemplate(objectMapper.readTree("{\"method\":\"GET\",\"path\":\"/api/v1/products/{id}\"}"))
                .build();
        TestResultEntity result = TestResultEntity.builder()
                .id(resultId)
                .testRunId(runId)
                .testCaseId(tcId)
                .status("FAILED")
                .httpStatus(200)
                .responseTimeMs(42L)
                .assertionDetails(objectMapper.readTree("""
                        [
                          {"type":"STATUS_CODE","passed":true,"expected":200,"actual":200},
                          {"type":"JSON_SCHEMA","passed":false,"message":"$.name: is missing"}
                        ]
                        """))
                .errorMessage("JSON_SCHEMA mismatch")
                .build();

        when(testResultRepository.findById(resultId)).thenReturn(Optional.of(result));
        when(testRunRepository.findById(runId)).thenReturn(Optional.of(run));
        when(projectService.getAccessibleProject(projectId, userId)).thenReturn(ProjectEntity.builder().id(projectId).build());
        when(testCaseRepository.findById(tcId)).thenReturn(Optional.of(tc));

        var explanation = aiAssistantService.explainTestResult(resultId, userId);

        assertEquals("SCHEMA_CONTRACT_DRIFT", explanation.getIssueType());
        assertEquals("HIGH", explanation.getSeverity());
        assertEquals(2, explanation.getAssertionExplanations().size());
        assertNotNull(explanation.getPlainSummary());
        assertNotNull(explanation.getRecommendation());
    }

    @Test
    void explainTestResult_explainsPassedResultAsHealthy() throws Exception {
        UUID runId = UUID.randomUUID();
        UUID resultId = UUID.randomUUID();
        UUID tcId = UUID.randomUUID();

        TestRunEntity run = TestRunEntity.builder().id(runId).projectId(projectId).status("COMPLETED").build();
        TestCaseEntity tc = TestCaseEntity.builder()
                .id(tcId)
                .name("[VALID] POST /api/v1/users")
                .testType("VALID")
                .requestTemplate(objectMapper.readTree("{\"method\":\"POST\",\"path\":\"/api/v1/users\"}"))
                .build();
        TestResultEntity result = TestResultEntity.builder()
                .id(resultId)
                .testRunId(runId)
                .testCaseId(tcId)
                .status("PASSED")
                .httpStatus(201)
                .responseTimeMs(35L)
                .assertionDetails(objectMapper.readTree("[{\"type\":\"STATUS_CODE\",\"passed\":true,\"expected\":201,\"actual\":201}]"))
                .build();

        when(testResultRepository.findById(resultId)).thenReturn(Optional.of(result));
        when(testRunRepository.findById(runId)).thenReturn(Optional.of(run));
        when(projectService.getAccessibleProject(projectId, userId)).thenReturn(ProjectEntity.builder().id(projectId).build());
        when(testCaseRepository.findById(tcId)).thenReturn(Optional.of(tc));

        var explanation = aiAssistantService.explainTestResult(resultId, userId);

        assertEquals("PASSED", explanation.getIssueType());
        assertEquals("HEALTHY", explanation.getSeverity());
        assertEquals(1, explanation.getAssertionExplanations().size());
    }

    @Test
    void deleteSuggestion_checksWriteAccessAndDeletes() {
        UUID suggestionId = UUID.randomUUID();
        AiSuggestionEntity suggestion = AiSuggestionEntity.builder()
                .id(suggestionId)
                .projectId(projectId)
                .operationId(operationId)
                .status("REJECTED")
                .build();

        when(aiSuggestionRepository.findById(suggestionId)).thenReturn(Optional.of(suggestion));
        when(projectService.getAccessibleProject(projectId, userId)).thenReturn(ProjectEntity.builder().id(projectId).build());

        aiAssistantService.deleteSuggestion(suggestionId, userId);

        verify(projectService).requireWriteAccess(projectId, userId);
        verify(aiSuggestionRepository).delete(suggestion);
    }
}
