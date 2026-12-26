package com.platform.service;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.platform.dto.testcase.TestCaseDto;
import com.platform.dto.testrun.TestRunCreateRequest;
import com.platform.dto.testrun.TestRunResponse;
import com.platform.entity.EnvironmentEntity;
import com.platform.entity.ProjectEntity;
import com.platform.entity.TestResultEntity;
import com.platform.entity.TestRunEntity;
import com.platform.entity.TestSuiteEntity;
import com.platform.exception.BadRequestException;
import com.platform.exception.ResourceNotFoundException;
import com.platform.rabbitmq.JobPublisher;
import com.platform.rabbitmq.model.JobPayload;
import com.platform.repository.EnvironmentRepository;
import com.platform.repository.ProjectRepository;
import com.platform.repository.TestResultRepository;
import com.platform.repository.TestRunRepository;
import com.platform.repository.TestSuiteRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
public class TestRunService {

    private static final Logger log = LoggerFactory.getLogger(TestRunService.class);

    private final TestRunRepository testRunRepository;
    private final TestResultRepository testResultRepository;
    private final ProjectRepository projectRepository;
    private final EnvironmentRepository environmentRepository;
    private final TestSuiteRepository testSuiteRepository;
    private final ProjectService projectService;
    private final EnvironmentService environmentService;
    private final EnvironmentVariableService variableService;
    private final TestSuiteService testSuiteService;
    private final JobPublisher jobPublisher;
    private final ObjectMapper objectMapper;

    public TestRunService(
            TestRunRepository testRunRepository,
            TestResultRepository testResultRepository,
            ProjectRepository projectRepository,
            EnvironmentRepository environmentRepository,
            TestSuiteRepository testSuiteRepository,
            ProjectService projectService,
            EnvironmentService environmentService,
            EnvironmentVariableService variableService,
            TestSuiteService testSuiteService,
            JobPublisher jobPublisher,
            ObjectMapper objectMapper
    ) {
        this.testRunRepository = testRunRepository;
        this.testResultRepository = testResultRepository;
        this.projectRepository = projectRepository;
        this.environmentRepository = environmentRepository;
        this.testSuiteRepository = testSuiteRepository;
        this.projectService = projectService;
        this.environmentService = environmentService;
        this.variableService = variableService;
        this.testSuiteService = testSuiteService;
        this.jobPublisher = jobPublisher;
        this.objectMapper = objectMapper;
    }

    @Transactional
    public TestRunResponse createAndTriggerTestRun(TestRunCreateRequest request, UUID userId) {
        // 1. Validate project access & write permission
        ProjectEntity project = projectService.getAccessibleProject(request.getProjectId(), userId);
        projectService.requireWriteAccess(project.getId(), userId);

        // 2. Validate environment
        EnvironmentEntity environment = environmentService.getAccessibleEnvironment(request.getEnvironmentId(), userId);
        if (!environment.getProjectId().equals(project.getId())) {
            throw new BadRequestException("Environment does not belong to the selected project");
        }

        // 3. Validate suite
        TestSuiteEntity suite = testSuiteService.getAccessibleSuite(request.getSuiteId(), userId);
        if (!suite.getProjectId().equals(project.getId())) {
            throw new BadRequestException("TestSuite does not belong to the selected project");
        }

        // 4. Retrieve active test cases in suite
        List<TestCaseDto> allCases = testSuiteService.getTestCasesInSuite(request.getSuiteId(), userId);
        if (allCases.isEmpty()) {
            throw new BadRequestException("Cannot run an empty TestSuite. Please add at least one test case.");
        }
        List<TestCaseDto> testCases = allCases.stream()
                .filter(tc -> !Boolean.FALSE.equals(tc.getIsActive()))
                .collect(Collectors.toList());
        if (testCases.isEmpty()) {
            throw new BadRequestException("Cannot run TestSuite: all test cases are currently disabled (inactive).");
        }

        // 5. Create TestRun record (status = QUEUED)
        TestRunEntity testRun = TestRunEntity.builder()
                .projectId(project.getId())
                .environmentId(environment.getId())
                .suiteId(suite.getId())
                .status("QUEUED")
                .totalTests(testCases.size())
                .passedTests(0)
                .failedTests(0)
                .skippedTests(0)
                .durationMs(0L)
                .build();

        TestRunEntity savedRun = testRunRepository.save(testRun);

        // 6. Build and publish JobPayload to RabbitMQ
        try {
            Map<String, Object> rawVariables = variableService.getRawVariablesMap(environment.getId());

            List<JobPayload.TestCasePayload> payloadTestCases = new ArrayList<>();
            for (int i = 0; i < testCases.size(); i++) {
                TestCaseDto tc = testCases.get(i);
                payloadTestCases.add(toJobTestCasePayload(tc, i + 1));
            }

            JobPayload jobPayload = JobPayload.builder()
                    .jobId(UUID.randomUUID())
                    .testRunId(savedRun.getId())
                    .projectId(project.getId())
                    .environment(JobPayload.EnvironmentPayload.builder()
                            .id(environment.getId())
                            .name(environment.getName())
                            .baseUrl(environment.getBaseUrl())
                            .variables(rawVariables)
                            .build())
                    .settings(JobPayload.SettingsPayload.builder()
                            .timeoutMs(request.getTimeoutMs() != null ? request.getTimeoutMs() : 10000L)
                            .maxRetries(request.getMaxRetries() != null ? request.getMaxRetries() : 0)
                            .concurrency(request.getConcurrency() != null ? request.getConcurrency() : 1)
                            .stopOnFirstFailure(Boolean.TRUE.equals(request.getStopOnFirstFailure()))
                            .build())
                    .testCases(payloadTestCases)
                    .build();

            savedRun.setStartedAt(Instant.now());
            savedRun.setStatus("RUNNING");
            savedRun = testRunRepository.save(savedRun);

            // Publish to RabbitMQ strictly after the DB transaction commits so the Worker
            // always sees the committed test_runs row before inserting into test_results.
            if (TransactionSynchronizationManager.isActualTransactionActive()) {
                final UUID committedRunId = savedRun.getId();
                TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                    @Override
                    public void afterCommit() {
                        try {
                            jobPublisher.publishJob(jobPayload);
                        } catch (Exception ex) {
                            log.error("Failed to publish test execution job after commit for runId={}: {}",
                                    committedRunId, ex.getMessage(), ex);
                            testRunRepository.findById(committedRunId).ifPresent(failedRun -> {
                                failedRun.setStatus("FAILED");
                                failedRun.setFinishedAt(Instant.now());
                                testRunRepository.save(failedRun);
                            });
                        }
                    }
                });
            } else {
                jobPublisher.publishJob(jobPayload);
            }
        } catch (Exception ex) {
            log.error("Failed to publish test execution job to RabbitMQ: {}", ex.getMessage(), ex);
            savedRun.setStatus("FAILED");
            savedRun.setFinishedAt(Instant.now());
            testRunRepository.save(savedRun);
            throw new BadRequestException("Failed to dispatch test execution job to broker: " + ex.getMessage());
        }

        return toResponse(savedRun, project.getName(), environment.getName(), suite.getName());
    }

    @Transactional
    public List<TestRunResponse> getTestRuns(UUID projectId, UUID userId) {
        projectService.getAccessibleProject(projectId, userId);
        List<TestRunEntity> runs = testRunRepository.findByProjectIdOrderByCreatedAtDesc(projectId);

        return runs.stream().map(run -> {
            syncRunStatus(run);
            return toResponseWithLookups(run);
        }).collect(Collectors.toList());
    }

    @Transactional
    public TestRunResponse getTestRunById(UUID runId, UUID userId) {
        TestRunEntity run = testRunRepository.findById(runId)
                .orElseThrow(() -> new ResourceNotFoundException("TestRun not found with id: " + runId));
        projectService.getAccessibleProject(run.getProjectId(), userId);

        syncRunStatus(run);
        return toResponseWithLookups(run);
    }

    @Transactional
    public TestRunResponse cancelTestRun(UUID runId, UUID userId) {
        TestRunEntity run = testRunRepository.findById(runId)
                .orElseThrow(() -> new ResourceNotFoundException("TestRun not found with id: " + runId));
        projectService.getAccessibleProject(run.getProjectId(), userId);
        projectService.requireWriteAccess(run.getProjectId(), userId);

        if ("COMPLETED".equals(run.getStatus()) || "FAILED".equals(run.getStatus())) {
            throw new BadRequestException("Cannot cancel an already finished test run");
        }

        run.setStatus("CANCELLED");
        run.setFinishedAt(Instant.now());
        if (run.getStartedAt() != null) {
            run.setDurationMs(Duration.between(run.getStartedAt(), run.getFinishedAt()).toMillis());
        }
        TestRunEntity saved = testRunRepository.save(run);
        return toResponseWithLookups(saved);
    }

    @Transactional
    public TestRunResponse rerunTestRun(UUID runId, UUID userId) {
        TestRunEntity existingRun = testRunRepository.findById(runId)
                .orElseThrow(() -> new ResourceNotFoundException("TestRun not found with id: " + runId));
        projectService.getAccessibleProject(existingRun.getProjectId(), userId);
        projectService.requireWriteAccess(existingRun.getProjectId(), userId);

        if (existingRun.getSuiteId() == null) {
            throw new BadRequestException("Cannot rerun a test run without an associated TestSuite");
        }
        if (existingRun.getEnvironmentId() == null) {
            throw new BadRequestException("Cannot rerun because the original Environment was deleted. Please start a new Test Run with an active Environment.");
        }

        TestRunCreateRequest rerunRequest = TestRunCreateRequest.builder()
                .projectId(existingRun.getProjectId())
                .suiteId(existingRun.getSuiteId())
                .environmentId(existingRun.getEnvironmentId())
                .build();

        return createAndTriggerTestRun(rerunRequest, userId);
    }

    @Transactional
    public void deleteTestRun(UUID runId, UUID userId) {
        TestRunEntity run = testRunRepository.findById(runId)
                .orElseThrow(() -> new ResourceNotFoundException("TestRun not found with id: " + runId));
        projectService.getAccessibleProject(run.getProjectId(), userId);
        projectService.requireWriteAccess(run.getProjectId(), userId);
        testResultRepository.deleteByTestRunId(runId);
        testRunRepository.delete(run);
    }

    /**
     * Synchronizes the in-flight status and pass/fail counters of a TestRun
     * against actual TestResults written by Worker to the database.
     */
    @Transactional
    public void syncRunStatus(TestRunEntity run) {
        if ("CANCELLED".equals(run.getStatus())) {
            return;
        }

        List<TestResultEntity> results = testResultRepository.findByTestRunIdOrderByCreatedAtAsc(run.getId());
        if (results.isEmpty()) {
            return;
        }

        int passed = 0;
        int failed = 0;
        int skipped = 0;

        for (TestResultEntity res : results) {
            String s = res.getStatus();
            if ("PASSED".equalsIgnoreCase(s)) {
                passed++;
            } else if ("FAILED".equalsIgnoreCase(s) || "ERROR".equalsIgnoreCase(s)) {
                failed++;
            } else if ("SKIPPED".equalsIgnoreCase(s)) {
                skipped++;
            }
        }

        run.setPassedTests(passed);
        run.setFailedTests(failed);
        run.setSkippedTests(skipped);

        if (run.getStartedAt() == null && !results.isEmpty()) {
            run.setStartedAt(results.get(0).getCreatedAt());
        }

        int total = run.getTotalTests() != null ? run.getTotalTests() : 0;
        int totalRecorded = passed + failed + skipped;

        if (totalRecorded >= total && total > 0) {
            if (failed > 0) {
                run.setStatus("FAILED");
            } else {
                run.setStatus("COMPLETED");
            }
            if (run.getFinishedAt() == null) {
                Instant lastFinished = results.get(results.size() - 1).getCreatedAt();
                run.setFinishedAt(lastFinished != null ? lastFinished : Instant.now());
            }
            if (run.getStartedAt() != null && run.getFinishedAt() != null) {
                run.setDurationMs(Math.max(1, Duration.between(run.getStartedAt(), run.getFinishedAt()).toMillis()));
            }
        } else if ("QUEUED".equals(run.getStatus())) {
            run.setStatus("RUNNING");
        }

        testRunRepository.save(run);
    }

    private JobPayload.TestCasePayload toJobTestCasePayload(TestCaseDto tc, int orderIndex) {
        JsonNode template = tc.getRequestTemplate();

        String method = "GET";
        String path = "/";
        Map<String, Object> headers = Collections.emptyMap();
        Map<String, Object> pathParams = Collections.emptyMap();
        Map<String, Object> queryParams = Collections.emptyMap();
        Object body = null;

        if (template != null) {
            if (template.hasNonNull("method")) {
                method = template.get("method").asText();
            }
            if (template.hasNonNull("path")) {
                path = template.get("path").asText();
            }
            if (template.hasNonNull("headers")) {
                headers = objectMapper.convertValue(template.get("headers"), new TypeReference<>() {});
                headers.values().removeIf(java.util.Objects::isNull);
            }
            if (template.hasNonNull("pathParams")) {
                pathParams = objectMapper.convertValue(template.get("pathParams"), new TypeReference<>() {});
                pathParams.values().removeIf(java.util.Objects::isNull);
            }
            if (template.hasNonNull("queryParams")) {
                queryParams = objectMapper.convertValue(template.get("queryParams"), new TypeReference<>() {});
            }
            if (template.hasNonNull("body")) {
                body = objectMapper.convertValue(template.get("body"), Object.class);
            }
        }

        List<JsonNode> assertionsList = new ArrayList<>();
        if (tc.getAssertionRules() != null && tc.getAssertionRules().isArray()) {
            tc.getAssertionRules().forEach(assertionsList::add);
        }

        List<JsonNode> extractionsList = new ArrayList<>();
        if (tc.getExtractionRules() != null && tc.getExtractionRules().isArray()) {
            tc.getExtractionRules().forEach(extractionsList::add);
        }

        return JobPayload.TestCasePayload.builder()
                .id(tc.getId())
                .operationId(tc.getOperationId() != null ? tc.getOperationId().toString() : "op-" + tc.getId())
                .name(tc.getName())
                .testType(tc.getTestType())
                .orderIndex(orderIndex)
                .request(JobPayload.RequestPayload.builder()
                        .method(method)
                        .path(path)
                        .headers(headers)
                        .pathParams(pathParams)
                        .queryParams(queryParams)
                        .body(body)
                        .build())
                .assertions(assertionsList)
                .extractions(extractionsList)
                .build();
    }

    private TestRunResponse toResponseWithLookups(TestRunEntity run) {
        String projectName = projectRepository.findById(run.getProjectId())
                .map(ProjectEntity::getName).orElse("Unknown Project");
        String envName = run.getEnvironmentId() != null
                ? environmentRepository.findById(run.getEnvironmentId()).map(EnvironmentEntity::getName).orElse("Deleted Environment")
                : "Deleted Environment";
        String suiteName = run.getSuiteId() != null
                ? testSuiteRepository.findById(run.getSuiteId()).map(TestSuiteEntity::getName).orElse("Ad-hoc Suite")
                : "Ad-hoc Suite";

        return toResponse(run, projectName, envName, suiteName);
    }

    private TestRunResponse toResponse(TestRunEntity run, String projectName, String envName, String suiteName) {
        int total = run.getTotalTests() != null ? run.getTotalTests() : 0;
        int passed = run.getPassedTests() != null ? run.getPassedTests() : 0;
        double passRate = total > 0 ? Math.round(((double) passed / total) * 1000.0) / 10.0 : 0.0;

        return TestRunResponse.builder()
                .id(run.getId())
                .projectId(run.getProjectId())
                .projectName(projectName)
                .environmentId(run.getEnvironmentId())
                .environmentName(envName)
                .suiteId(run.getSuiteId())
                .suiteName(suiteName)
                .status(run.getStatus())
                .totalTests(total)
                .passedTests(passed)
                .failedTests(run.getFailedTests() != null ? run.getFailedTests() : 0)
                .skippedTests(run.getSkippedTests() != null ? run.getSkippedTests() : 0)
                .passRate(passRate)
                .startedAt(run.getStartedAt())
                .finishedAt(run.getFinishedAt())
                .durationMs(run.getDurationMs() != null ? run.getDurationMs() : 0L)
                .createdAt(run.getCreatedAt())
                .build();
    }
}
