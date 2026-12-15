package com.platform.service;

import com.platform.dto.explorer.ApiOperationDto;
import com.platform.dto.explorer.ApiSpecDto;
import com.platform.dto.openapi.ConfigureChainRequest;
import com.platform.dto.openapi.GenerateTestsRequest;
import com.platform.dto.openapi.GenerateTestsResponse;
import com.platform.dto.openapi.ImportSpecResponse;
import com.platform.dto.testcase.TestCaseDto;
import com.platform.entity.ApiOperationEntity;
import com.platform.entity.ApiSpecEntity;
import com.platform.entity.TestCaseEntity;
import com.platform.entity.TestSuiteEntity;
import com.platform.entity.TestSuiteTestCaseEntity;
import com.platform.exception.BadRequestException;
import com.platform.exception.ResourceNotFoundException;
import com.platform.openapi.ApiOperation;
import com.platform.openapi.ApiSpec;
import com.platform.openapi.OpenApiImportService;
import com.platform.repository.AiSuggestionRepository;
import com.platform.repository.ApiOperationRepository;
import com.platform.repository.ApiSpecRepository;
import com.platform.repository.TestCaseRepository;
import com.platform.repository.TestResultRepository;
import com.platform.repository.TestSuiteRepository;
import com.platform.repository.TestSuiteTestCaseRepository;
import com.platform.testgenerator.TestCaseChainService;
import com.platform.testgenerator.TestGeneratorService;
import jakarta.persistence.EntityManager;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

@Service
public class OpenApiPlatformService {

    private static final Logger log = LoggerFactory.getLogger(OpenApiPlatformService.class);
    private static final int MAX_REMOTE_SPEC_BYTES = 5 * 1024 * 1024;
    private final HttpClient httpClient = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(10))
            .followRedirects(HttpClient.Redirect.NORMAL)
            .build();

    private final OpenApiImportService openApiImportService;
    private final TestGeneratorService testGeneratorService;
    private final TestCaseChainService testCaseChainService;
    private final ProjectService projectService;
    private final TestSuiteService testSuiteService;
    private final TestCaseService testCaseService;
    private final ApiSpecRepository apiSpecRepository;
    private final ApiOperationRepository apiOperationRepository;
    private final TestCaseRepository testCaseRepository;
    private final TestSuiteRepository testSuiteRepository;
    private final TestSuiteTestCaseRepository suiteTestCaseRepository;
    private final AiSuggestionRepository aiSuggestionRepository;
    private final TestResultRepository testResultRepository;
    private final EntityManager entityManager;

    public OpenApiPlatformService(
            OpenApiImportService openApiImportService,
            TestGeneratorService testGeneratorService,
            TestCaseChainService testCaseChainService,
            ProjectService projectService,
            TestSuiteService testSuiteService,
            TestCaseService testCaseService,
            ApiSpecRepository apiSpecRepository,
            ApiOperationRepository apiOperationRepository,
            TestCaseRepository testCaseRepository,
            TestSuiteRepository testSuiteRepository,
            TestSuiteTestCaseRepository suiteTestCaseRepository,
            AiSuggestionRepository aiSuggestionRepository,
            TestResultRepository testResultRepository,
            EntityManager entityManager
    ) {
        this.openApiImportService = openApiImportService;
        this.testGeneratorService = testGeneratorService;
        this.testCaseChainService = testCaseChainService;
        this.projectService = projectService;
        this.testSuiteService = testSuiteService;
        this.testCaseService = testCaseService;
        this.apiSpecRepository = apiSpecRepository;
        this.apiOperationRepository = apiOperationRepository;
        this.testCaseRepository = testCaseRepository;
        this.testSuiteRepository = testSuiteRepository;
        this.suiteTestCaseRepository = suiteTestCaseRepository;
        this.aiSuggestionRepository = aiSuggestionRepository;
        this.testResultRepository = testResultRepository;
        this.entityManager = entityManager;
    }

    @Transactional
    public ImportSpecResponse importSpec(UUID projectId, String filename, String rawContent, UUID userId) {
        projectService.getAccessibleProject(projectId, userId);
        projectService.requireWriteAccess(projectId, userId);

        OpenApiImportService.ImportResult imported = openApiImportService.importSpec(projectId, filename, rawContent);
        ApiSpec spec = imported.spec();
        List<ApiOperation> ops = imported.operations();

        ApiSpecDto specDto = ApiSpecDto.builder()
                .id(spec.getId())
                .projectId(spec.getProjectId())
                .title(spec.getTitle())
                .version(spec.getVersion())
                .format(spec.getFormat().name())
                .operationCount(ops.size())
                .createdAt(spec.getCreatedAt())
                .build();

        List<ApiOperationDto> operationDtos = ops.stream()
                .map(op -> ApiOperationDto.builder()
                        .id(op.getId())
                        .specId(spec.getId())
                        .method(op.getMethod())
                        .path(op.getPath())
                        .operationId(op.getOperationId())
                        .summary(op.getSummary())
                        .parameters(op.getParameters())
                        .requestSchema(op.getRequestSchema())
                        .responsesSchema(op.getResponsesSchema())
                        .security(op.getSecurity())
                        .createdAt(op.getCreatedAt())
                        .build())
                .toList();

        return ImportSpecResponse.builder()
                .spec(specDto)
                .operations(operationDtos)
                .build();
    }

    @Transactional
    public ImportSpecResponse importSpecFromUrl(UUID projectId, String specUrl, UUID userId) {
        projectService.getAccessibleProject(projectId, userId);
        projectService.requireWriteAccess(projectId, userId);

        URI uri;
        try {
            uri = URI.create(specUrl == null ? "" : specUrl.trim());
        } catch (IllegalArgumentException ex) {
            throw new BadRequestException("Invalid OpenAPI spec URL: " + ex.getMessage());
        }
        String scheme = uri.getScheme() == null ? "" : uri.getScheme().toLowerCase(Locale.ROOT);
        if (!("http".equals(scheme) || "https".equals(scheme)) || uri.getHost() == null || uri.getHost().isBlank()) {
            throw new BadRequestException("OpenAPI spec URL must be a valid HTTP or HTTPS URL");
        }

        HttpResponse<String> response;
        try {
            HttpRequest httpReq = HttpRequest.newBuilder()
                    .uri(uri)
                    .timeout(Duration.ofSeconds(15))
                    .header("Accept", "application/json, application/yaml, text/yaml, */*")
                    .GET()
                    .build();
            response = httpClient.send(httpReq, HttpResponse.BodyHandlers.ofString());
        } catch (Exception ex) {
            throw new BadRequestException("Failed to fetch OpenAPI spec from URL: " + ex.getMessage());
        }

        if (response.statusCode() < 200 || response.statusCode() >= 300) {
            throw new BadRequestException("Remote OpenAPI URL returned HTTP " + response.statusCode());
        }
        String body = response.body();
        if (body == null || body.isBlank()) {
            throw new BadRequestException("Remote OpenAPI URL returned an empty response");
        }
        if (body.length() > MAX_REMOTE_SPEC_BYTES) {
            throw new BadRequestException("Remote OpenAPI spec exceeds maximum allowed size (5 MB)");
        }

        String trimmed = body.trim();
        String path = uri.getPath() == null ? "" : uri.getPath().toLowerCase(Locale.ROOT);
        String filename;
        if (path.endsWith(".yaml") || path.endsWith(".yml")) {
            filename = "remote-spec.yaml";
        } else if (path.endsWith(".json") || trimmed.startsWith("{")) {
            filename = "remote-spec.json";
        } else {
            filename = "remote-spec.yaml";
        }

        return importSpec(projectId, filename, body, userId);
    }

    @Transactional
    public void deleteSpec(UUID specId, UUID userId) {
        ApiSpecEntity spec = apiSpecRepository.findById(specId)
                .orElseThrow(() -> new ResourceNotFoundException("API Spec not found with id: " + specId));
        projectService.getAccessibleProject(spec.getProjectId(), userId);
        projectService.requireWriteAccess(spec.getProjectId(), userId);

        List<ApiOperationEntity> operations = apiOperationRepository.findBySpecId(specId);
        if (!operations.isEmpty()) {
            List<UUID> operationIds = operations.stream().map(ApiOperationEntity::getId).toList();
            aiSuggestionRepository.deleteByOperationIdIn(operationIds);

            List<TestCaseEntity> testCases = testCaseRepository.findByOperationIdIn(operationIds);
            if (!testCases.isEmpty()) {
                List<UUID> testCaseIds = testCases.stream().map(TestCaseEntity::getId).toList();
                testResultRepository.clearTestCaseReference(testCaseIds);
                suiteTestCaseRepository.deleteByTestCaseIdIn(testCaseIds);
                testCaseRepository.deleteAll(testCases);
                entityManager.flush();
            }

            apiOperationRepository.deleteAll(operations);
            entityManager.flush();
        }

        apiSpecRepository.delete(spec);
        entityManager.flush();
    }

    @Transactional
    public GenerateTestsResponse generateTestsForOperation(UUID operationId, GenerateTestsRequest request, UUID userId) {
        ApiOperationEntity operation = apiOperationRepository.findById(operationId)
                .orElseThrow(() -> new ResourceNotFoundException("API Operation not found with id: " + operationId));
        ApiSpecEntity spec = apiSpecRepository.findById(operation.getSpecId())
                .orElseThrow(() -> new ResourceNotFoundException("API Spec not found with id: " + operation.getSpecId()));
        projectService.getAccessibleProject(spec.getProjectId(), userId);
        projectService.requireWriteAccess(spec.getProjectId(), userId);

        TestSuiteEntity targetSuite = resolveTargetSuite(spec.getProjectId(), request, userId);
        UUID targetSuiteId = targetSuite != null ? targetSuite.getId() : null;
        int startOrder = resolveStartOrder(targetSuiteId, request);

        List<com.platform.testgenerator.TestCaseDto> generated =
                testGeneratorService.generateCases(operationId, targetSuiteId, startOrder);

        List<TestCaseDto> platformCases = syncGeneratedCases(spec.getProjectId(), targetSuiteId, operationId, generated);

        return GenerateTestsResponse.builder()
                .suiteId(targetSuiteId)
                .suiteName(targetSuite != null ? targetSuite.getName() : null)
                .generatedCount(platformCases.size())
                .testCases(platformCases)
                .skippedOperations(Collections.emptyList())
                .build();
    }

    @Transactional
    public GenerateTestsResponse generateTestsForSpec(UUID specId, GenerateTestsRequest request, UUID userId) {
        ApiSpecEntity spec = apiSpecRepository.findById(specId)
                .orElseThrow(() -> new ResourceNotFoundException("API Spec not found with id: " + specId));
        projectService.getAccessibleProject(spec.getProjectId(), userId);
        projectService.requireWriteAccess(spec.getProjectId(), userId);

        List<ApiOperationEntity> operations = apiOperationRepository.findBySpecId(specId);
        if (operations.isEmpty()) {
            throw new BadRequestException("API Spec has no operations to generate tests for");
        }

        TestSuiteEntity targetSuite = resolveTargetSuite(spec.getProjectId(), request, userId);
        UUID targetSuiteId = targetSuite != null ? targetSuite.getId() : null;
        int nextOrder = resolveStartOrder(targetSuiteId, request);

        List<TestCaseDto> allGenerated = new ArrayList<>();
        List<String> skipped = new ArrayList<>();

        for (ApiOperationEntity op : operations) {
            try {
                List<com.platform.testgenerator.TestCaseDto> generated =
                        testGeneratorService.generateCases(op.getId(), targetSuiteId, nextOrder);
                List<TestCaseDto> synced = syncGeneratedCases(spec.getProjectId(), targetSuiteId, op.getId(), generated);
                allGenerated.addAll(synced);
                nextOrder += generated.size();
            } catch (IllegalArgumentException ex) {
                log.warn("Skipped generating test cases for {} {}: {}", op.getMethod(), op.getPath(), ex.getMessage());
                skipped.add(op.getMethod() + " " + op.getPath() + ": " + ex.getMessage());
            }
        }

        return GenerateTestsResponse.builder()
                .suiteId(targetSuiteId)
                .suiteName(targetSuite != null ? targetSuite.getName() : null)
                .generatedCount(allGenerated.size())
                .testCases(allGenerated)
                .skippedOperations(skipped)
                .build();
    }

    @Transactional
    public List<TestCaseDto> configureChain(ConfigureChainRequest request, UUID userId) {
        if (request == null || request.getSteps() == null || request.getSteps().size() < 2) {
            throw new BadRequestException("A test chain requires at least two steps");
        }

        if (request.getSuiteId() != null) {
            testSuiteService.getAccessibleSuite(request.getSuiteId(), userId);
        }

        Set<UUID> sharedSuiteIds = null;
        for (ConfigureChainRequest.StepRequest step : request.getSteps()) {
            TestCaseEntity accessible = testCaseService.getAccessibleTestCase(step.getTestCaseId(), userId);
            if (accessible.getProjectId() != null) {
                projectService.requireWriteAccess(accessible.getProjectId(), userId);
            }
            if (request.getSuiteId() != null) {
                boolean inSuite = request.getSuiteId().equals(accessible.getSuiteId())
                        || suiteTestCaseRepository.existsBySuiteIdAndTestCaseId(request.getSuiteId(), step.getTestCaseId());
                if (!inSuite) {
                    throw new BadRequestException("TestCase " + step.getTestCaseId() + " does not belong to the specified TestSuite");
                }
            } else {
                Set<UUID> stepSuites = new LinkedHashSet<>();
                if (accessible.getSuiteId() != null) {
                    stepSuites.add(accessible.getSuiteId());
                }
                suiteTestCaseRepository.findByTestCaseId(step.getTestCaseId())
                        .forEach(join -> stepSuites.add(join.getSuiteId()));
                if (sharedSuiteIds == null) {
                    sharedSuiteIds = stepSuites;
                } else {
                    sharedSuiteIds.retainAll(stepSuites);
                }
            }
        }

        Set<UUID> suitesToReorder = request.getSuiteId() != null
                ? Set.of(request.getSuiteId())
                : (sharedSuiteIds != null ? sharedSuiteIds : Collections.emptySet());

        int firstOrderIndex = request.getFirstOrderIndex() != null ? request.getFirstOrderIndex() : 1;

        List<TestCaseChainService.Step> chainSteps = request.getSteps().stream()
                .map(step -> {
                    List<TestCaseChainService.Extraction> extractions = step.getExtractions() == null
                            ? List.of()
                            : step.getExtractions().stream()
                                    .map(e -> new TestCaseChainService.Extraction(
                                            e.getVariableName(),
                                            e.getSource(),
                                            e.getJsonPath(),
                                            e.getHeaderName()))
                                    .toList();
                    Map<String, String> bindings = step.getBindings() == null ? Map.of() : step.getBindings();
                    return new TestCaseChainService.Step(step.getTestCaseId(), extractions, bindings);
                })
                .toList();

        List<com.platform.testgenerator.TestCaseDto> updated =
                testCaseChainService.configure(chainSteps, firstOrderIndex);

        // Flush GeneratedTestCaseEntity updates and clear the persistence context so
        // TestCaseEntity reloads fresh requestTemplate, extractionRules, and orderIndex from DB.
        entityManager.flush();
        entityManager.clear();

        List<TestCaseDto> results = new ArrayList<>(updated.size());
        for (com.platform.testgenerator.TestCaseDto dto : updated) {
            TestCaseEntity entity = testCaseRepository.findById(dto.id()).orElse(null);
            if (entity != null) {
                for (UUID targetSuiteId : suitesToReorder) {
                    suiteTestCaseRepository.findBySuiteIdAndTestCaseId(targetSuiteId, entity.getId())
                            .ifPresent(join -> {
                                join.setOrderIndex(dto.orderIndex());
                                suiteTestCaseRepository.save(join);
                            });
                }
                results.add(toPlatformDto(entity));
            }
        }
        return results;
    }

    private TestSuiteEntity resolveTargetSuite(UUID projectId, GenerateTestsRequest request, UUID userId) {
        if (request == null) {
            return null;
        }
        if (request.getSuiteId() != null) {
            TestSuiteEntity suite = testSuiteService.getAccessibleSuite(request.getSuiteId(), userId);
            if (!suite.getProjectId().equals(projectId)) {
                throw new BadRequestException("TestSuite does not belong to the same project as the API Spec");
            }
            return suite;
        }
        if (request.getNewSuiteName() != null && !request.getNewSuiteName().isBlank()) {
            TestSuiteEntity created = TestSuiteEntity.builder()
                    .projectId(projectId)
                    .name(request.getNewSuiteName().trim())
                    .description("Auto-generated from OpenAPI specification")
                    .build();
            return testSuiteRepository.save(created);
        }
        return null;
    }

    private int resolveStartOrder(UUID targetSuiteId, GenerateTestsRequest request) {
        if (request != null && request.getFirstOrderIndex() != null) {
            return request.getFirstOrderIndex();
        }
        if (targetSuiteId != null) {
            return (int) suiteTestCaseRepository.countBySuiteId(targetSuiteId) + 1;
        }
        return 1;
    }

    private List<TestCaseDto> syncGeneratedCases(
            UUID projectId,
            UUID targetSuiteId,
            UUID operationId,
            List<com.platform.testgenerator.TestCaseDto> generated
    ) {
        // Ensure GeneratedTestCaseEntity inserts are flushed before reading via platform TestCaseEntity
        entityManager.flush();

        List<TestCaseDto> result = new ArrayList<>(generated.size());
        for (com.platform.testgenerator.TestCaseDto dto : generated) {
            if (targetSuiteId != null && !suiteTestCaseRepository.existsBySuiteIdAndTestCaseId(targetSuiteId, dto.id())) {
                TestSuiteTestCaseEntity membership = TestSuiteTestCaseEntity.builder()
                        .suiteId(targetSuiteId)
                        .testCaseId(dto.id())
                        .orderIndex(dto.orderIndex())
                        .build();
                suiteTestCaseRepository.save(membership);
            }

            TestCaseEntity entity = testCaseRepository.findById(dto.id()).orElse(null);
            if (entity != null) {
                if (entity.getProjectId() == null) {
                    entity.setProjectId(projectId);
                    entity = testCaseRepository.save(entity);
                }
                result.add(toPlatformDto(entity));
            } else {
                result.add(TestCaseDto.builder()
                        .id(dto.id())
                        .projectId(projectId)
                        .suiteId(targetSuiteId)
                        .operationId(operationId)
                        .name(dto.name())
                        .testType(dto.testType().name())
                        .requestTemplate(dto.request())
                        .assertionRules(dto.assertions())
                        .extractionRules(dto.extractions())
                        .orderIndex(dto.orderIndex())
                        .isActive(true)
                        .build());
            }
        }
        return result;
    }

    private TestCaseDto toPlatformDto(TestCaseEntity entity) {
        return TestCaseDto.builder()
                .id(entity.getId())
                .projectId(entity.getProjectId())
                .suiteId(entity.getSuiteId())
                .operationId(entity.getOperationId())
                .name(entity.getName())
                .testType(entity.getTestType())
                .requestTemplate(entity.getRequestTemplate())
                .assertionRules(entity.getAssertionRules())
                .extractionRules(entity.getExtractionRules())
                .orderIndex(entity.getOrderIndex())
                .isActive(entity.getIsActive())
                .createdAt(entity.getCreatedAt())
                .updatedAt(entity.getUpdatedAt())
                .build();
    }
}
