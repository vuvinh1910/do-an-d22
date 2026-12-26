package com.platform.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.platform.dto.report.EndpointFailureStat;
import com.platform.dto.report.FailedTestCaseSummary;
import com.platform.dto.report.ProjectReportResponse;
import com.platform.dto.report.TestRunDetailedReportResponse;
import com.platform.dto.testrun.TestRunResponse;
import com.platform.entity.EnvironmentEntity;
import com.platform.entity.ProjectEntity;
import com.platform.entity.TestCaseEntity;
import com.platform.entity.TestResultEntity;
import com.platform.entity.TestRunEntity;
import com.platform.entity.TestSuiteEntity;
import com.platform.exception.ResourceNotFoundException;
import com.platform.repository.EnvironmentRepository;
import com.platform.repository.ProjectRepository;
import com.platform.repository.TestCaseRepository;
import com.platform.repository.TestResultRepository;
import com.platform.repository.TestRunRepository;
import com.platform.repository.TestSuiteRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.net.URI;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
public class ReportService {

    private final ProjectService projectService;
    private final TestRunService testRunService;
    private final ProjectRepository projectRepository;
    private final TestRunRepository testRunRepository;
    private final TestResultRepository testResultRepository;
    private final EnvironmentRepository environmentRepository;
    private final TestSuiteRepository testSuiteRepository;
    private final TestCaseRepository testCaseRepository;

    public ReportService(
            ProjectService projectService,
            TestRunService testRunService,
            ProjectRepository projectRepository,
            TestRunRepository testRunRepository,
            TestResultRepository testResultRepository,
            EnvironmentRepository environmentRepository,
            TestSuiteRepository testSuiteRepository,
            TestCaseRepository testCaseRepository
    ) {
        this.projectService = projectService;
        this.testRunService = testRunService;
        this.projectRepository = projectRepository;
        this.testRunRepository = testRunRepository;
        this.testResultRepository = testResultRepository;
        this.environmentRepository = environmentRepository;
        this.testSuiteRepository = testSuiteRepository;
        this.testCaseRepository = testCaseRepository;
    }

    @Transactional
    public ProjectReportResponse getProjectReport(UUID projectId, UUID userId) {
        ProjectEntity project = projectService.getAccessibleProject(projectId, userId);

        List<TestRunEntity> runs = testRunRepository.findByProjectIdOrderByCreatedAtDesc(projectId);
        long totalPassed = 0;
        long totalFailed = 0;
        long totalTests = 0;
        long totalDuration = 0;
        int completedCount = 0;

        List<TestRunResponse> runResponses = new ArrayList<>();
        for (TestRunEntity run : runs) {
            if ("QUEUED".equals(run.getStatus()) || "RUNNING".equals(run.getStatus())) {
                testRunService.syncRunStatus(run);
            }
            totalPassed += run.getPassedTests() != null ? run.getPassedTests() : 0;
            totalFailed += run.getFailedTests() != null ? run.getFailedTests() : 0;
            totalTests += run.getTotalTests() != null ? run.getTotalTests() : 0;
            if (run.getDurationMs() != null && run.getDurationMs() > 0) {
                totalDuration += run.getDurationMs();
                completedCount++;
            }

            String envName = run.getEnvironmentId() != null
                    ? environmentRepository.findById(run.getEnvironmentId()).map(EnvironmentEntity::getName).orElse("Deleted Environment")
                    : "Deleted Environment";
            String suiteName = run.getSuiteId() != null
                    ? testSuiteRepository.findById(run.getSuiteId()).map(TestSuiteEntity::getName).orElse("Ad-hoc")
                    : "Ad-hoc";

            int total = run.getTotalTests() != null ? run.getTotalTests() : 0;
            int passed = run.getPassedTests() != null ? run.getPassedTests() : 0;
            double passRate = total > 0 ? Math.round(((double) passed / total) * 1000.0) / 10.0 : 0.0;

            runResponses.add(TestRunResponse.builder()
                    .id(run.getId())
                    .projectId(project.getId())
                    .projectName(project.getName())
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
                    .build());
        }

        List<TestResultEntity> allResults = testResultRepository.findAllByProjectId(projectId);
        Map<UUID, TestCaseEntity> testCasesById = loadTestCasesById(allResults);

        List<Long> latencies = allResults.stream()
                .map(TestResultEntity::getResponseTimeMs)
                .filter(v -> v != null && v >= 0)
                .sorted()
                .collect(Collectors.toList());

        long p95 = computePercentile(latencies, 0.95);
        long p99 = computePercentile(latencies, 0.99);
        Map<String, Long> errorCategories = buildErrorCategoryDistribution(allResults);
        List<EndpointFailureStat> endpointStats = buildEndpointFailureStats(allResults, testCasesById);

        double overallPassRate = totalTests > 0
                ? Math.round(((double) totalPassed / totalTests) * 10000.0) / 100.0
                : 0.0;
        double avgDuration = completedCount > 0 ? (double) totalDuration / completedCount : 0.0;

        return ProjectReportResponse.builder()
                .projectId(project.getId())
                .projectName(project.getName())
                .totalRuns(runs.size())
                .totalTestsExecuted(totalTests)
                .totalPassed(totalPassed)
                .totalFailed(totalFailed)
                .overallPassRate(overallPassRate)
                .averageDurationMs(Math.round(avgDuration * 10.0) / 10.0)
                .p95ResponseTimeMs(p95)
                .p99ResponseTimeMs(p99)
                .errorCategoryDistribution(errorCategories)
                .endpointFailureStats(endpointStats)
                .recentRuns(runResponses)
                .build();
    }

    @Transactional
    public TestRunDetailedReportResponse getTestRunReport(UUID runId, UUID userId) {
        TestRunEntity run = testRunRepository.findById(runId)
                .orElseThrow(() -> new ResourceNotFoundException("TestRun not found with id: " + runId));
        ProjectEntity project = projectService.getAccessibleProject(run.getProjectId(), userId);

        testRunService.syncRunStatus(run);

        String envName = run.getEnvironmentId() != null
                ? environmentRepository.findById(run.getEnvironmentId()).map(EnvironmentEntity::getName).orElse("Deleted Environment")
                : "Deleted Environment";
        String suiteName = run.getSuiteId() != null
                ? testSuiteRepository.findById(run.getSuiteId()).map(TestSuiteEntity::getName).orElse("Ad-hoc")
                : "Ad-hoc";

        List<TestResultEntity> results = testResultRepository.findByTestRunIdOrderByCreatedAtAsc(runId);
        Map<UUID, TestCaseEntity> testCasesById = loadTestCasesById(results);

        Map<String, Long> statusDistribution = new HashMap<>();
        List<Long> latencies = new ArrayList<>();
        List<FailedTestCaseSummary> failedCases = new ArrayList<>();

        int passed = 0;
        int failed = 0;
        int skipped = 0;

        for (TestResultEntity r : results) {
            String s = r.getStatus() != null ? r.getStatus().toUpperCase() : "UNKNOWN";
            statusDistribution.put(s, statusDistribution.getOrDefault(s, 0L) + 1);

            if (r.getResponseTimeMs() != null && r.getResponseTimeMs() >= 0) {
                latencies.add(r.getResponseTimeMs());
            }

            if ("PASSED".equalsIgnoreCase(s)) {
                passed++;
            } else if ("FAILED".equalsIgnoreCase(s) || "ERROR".equalsIgnoreCase(s)) {
                failed++;

                TestCaseEntity tc = r.getTestCaseId() != null ? testCasesById.get(r.getTestCaseId()) : null;
                String caseName = tc != null ? tc.getName()
                        : "Test Case " + (r.getTestCaseId() != null ? r.getTestCaseId() : "N/A");
                String testType = tc != null ? tc.getTestType() : "UNKNOWN";
                Integer expectedStatus = tc != null ? extractExpectedStatus(tc.getAssertionRules()) : null;

                String assertionFailure = extractAssertionFailureMessage(r.getAssertionDetails());

                failedCases.add(FailedTestCaseSummary.builder()
                        .testCaseId(r.getTestCaseId())
                        .name(caseName)
                        .testType(testType)
                        .httpStatus(r.getHttpStatus())
                        .expectedStatus(expectedStatus)
                        .responseTimeMs(r.getResponseTimeMs())
                        .errorMessage(r.getErrorMessage())
                        .assertionFailure(assertionFailure)
                        .build());
            } else if ("SKIPPED".equalsIgnoreCase(s)) {
                skipped++;
            }
        }

        Collections.sort(latencies);
        long p95 = computePercentile(latencies, 0.95);
        long p99 = computePercentile(latencies, 0.99);

        Map<String, Long> errorCategories = buildErrorCategoryDistribution(results);
        List<EndpointFailureStat> endpointStats = buildEndpointFailureStats(results, testCasesById);

        int total = run.getTotalTests() != null ? run.getTotalTests() : results.size();
        double passRate = total > 0 ? Math.round(((double) passed / total) * 1000.0) / 10.0 : 0.0;

        return TestRunDetailedReportResponse.builder()
                .runId(run.getId())
                .projectId(project.getId())
                .projectName(project.getName())
                .environmentName(envName)
                .suiteName(suiteName)
                .status(run.getStatus())
                .startedAt(run.getStartedAt())
                .finishedAt(run.getFinishedAt())
                .durationMs(run.getDurationMs() != null ? run.getDurationMs() : 0L)
                .total(total)
                .passed(passed)
                .failed(failed)
                .skipped(skipped)
                .passRate(passRate)
                .p95ResponseTimeMs(p95)
                .p99ResponseTimeMs(p99)
                .statusDistribution(statusDistribution)
                .errorCategoryDistribution(errorCategories)
                .endpointFailureStats(endpointStats)
                .failedTestCases(failedCases)
                .build();
    }

    private Map<UUID, TestCaseEntity> loadTestCasesById(List<TestResultEntity> results) {
        List<UUID> caseIds = results.stream()
                .map(TestResultEntity::getTestCaseId)
                .filter(id -> id != null)
                .distinct()
                .collect(Collectors.toList());
        if (caseIds.isEmpty()) {
            return Collections.emptyMap();
        }
        return testCaseRepository.findAllById(caseIds).stream()
                .collect(Collectors.toMap(TestCaseEntity::getId, Function.identity()));
    }

    private long computePercentile(List<Long> sortedLatencies, double percentile) {
        if (sortedLatencies == null || sortedLatencies.isEmpty()) {
            return 0L;
        }
        int index = (int) Math.ceil(percentile * sortedLatencies.size()) - 1;
        return sortedLatencies.get(Math.max(0, Math.min(index, sortedLatencies.size() - 1)));
    }

    private Map<String, Long> buildErrorCategoryDistribution(List<TestResultEntity> results) {
        Map<String, Long> categories = new HashMap<>();
        for (TestResultEntity r : results) {
            if (!"FAILED".equalsIgnoreCase(r.getStatus()) && !"ERROR".equalsIgnoreCase(r.getStatus())) {
                continue;
            }
            String category = classifyFailure(r);
            categories.put(category, categories.getOrDefault(category, 0L) + 1);
        }
        return categories;
    }

    private String classifyFailure(TestResultEntity r) {
        if ("ERROR".equalsIgnoreCase(r.getStatus())) {
            return "EXECUTION_ERROR";
        }
        JsonNode details = r.getAssertionDetails();
        if (details != null && details.isArray()) {
            for (JsonNode detail : details) {
                if (detail.has("passed") && !detail.get("passed").asBoolean()) {
                    String type = detail.has("type") ? detail.get("type").asText("") : "";
                    switch (type.toUpperCase()) {
                        case "STATUS_CODE":
                            return "STATUS_MISMATCH";
                        case "JSON_SCHEMA":
                            return "SCHEMA_VALIDATION";
                        case "RESPONSE_TIME":
                            return "LATENCY_EXCEEDED";
                        case "JSON_PATH":
                            return "JSON_PATH_MISMATCH";
                        case "HEADER":
                            return "HEADER_MISMATCH";
                        default:
                            return "ASSERTION_FAILED";
                    }
                }
            }
        }
        return "ASSERTION_FAILED";
    }

    private List<EndpointFailureStat> buildEndpointFailureStats(
            List<TestResultEntity> results,
            Map<UUID, TestCaseEntity> testCasesById
    ) {
        class EndpointAcc {
            String method;
            String path;
            long total;
            long failed;
            String commonError;
        }

        Map<String, EndpointAcc> map = new HashMap<>();

        for (TestResultEntity r : results) {
            String[] mp = resolveMethodAndPath(r, testCasesById);
            String method = mp[0];
            String path = mp[1];
            String key = method + " " + path;

            EndpointAcc acc = map.computeIfAbsent(key, k -> {
                EndpointAcc a = new EndpointAcc();
                a.method = method;
                a.path = path;
                return a;
            });
            acc.total++;

            if ("FAILED".equalsIgnoreCase(r.getStatus()) || "ERROR".equalsIgnoreCase(r.getStatus())) {
                acc.failed++;
                if (acc.commonError == null) {
                    String msg = extractAssertionFailureMessage(r.getAssertionDetails());
                    acc.commonError = msg != null ? msg : r.getErrorMessage();
                }
            }
        }

        return map.values().stream()
                .map(acc -> {
                    double failRate = acc.total > 0
                            ? Math.round(((double) acc.failed / acc.total) * 1000.0) / 10.0
                            : 0.0;
                    return EndpointFailureStat.builder()
                            .endpoint(acc.method + " " + acc.path)
                            .method(acc.method)
                            .path(acc.path)
                            .totalExecutions(acc.total)
                            .failedCount(acc.failed)
                            .failureRate(failRate)
                            .commonError(acc.commonError)
                            .build();
                })
                .sorted(Comparator.comparingLong(EndpointFailureStat::getFailedCount).reversed()
                        .thenComparingLong(EndpointFailureStat::getTotalExecutions).reversed())
                .collect(Collectors.toList());
    }

    private String[] resolveMethodAndPath(TestResultEntity r, Map<UUID, TestCaseEntity> testCasesById) {
        TestCaseEntity tc = r.getTestCaseId() != null ? testCasesById.get(r.getTestCaseId()) : null;
        if (tc != null && tc.getRequestTemplate() != null) {
            JsonNode tpl = tc.getRequestTemplate();
            String method = tpl.hasNonNull("method") ? tpl.get("method").asText("UNKNOWN").toUpperCase() : "UNKNOWN";
            String path = tpl.hasNonNull("path") ? tpl.get("path").asText("/") : "/";
            return new String[]{method, path};
        }
        if (r.getRequestSent() != null) {
            JsonNode sent = r.getRequestSent();
            String method = sent.hasNonNull("method") ? sent.get("method").asText("UNKNOWN").toUpperCase() : "UNKNOWN";
            String path = "/";
            if (sent.hasNonNull("url")) {
                String url = sent.get("url").asText();
                try {
                    String parsedPath = URI.create(url).getPath();
                    if (parsedPath != null && !parsedPath.isBlank()) {
                        path = parsedPath;
                    }
                } catch (Exception ignored) {
                    path = url;
                }
            }
            return new String[]{method, path};
        }
        return new String[]{"UNKNOWN", "/"};
    }

    private Integer extractExpectedStatus(JsonNode assertionRules) {
        if (assertionRules != null && assertionRules.isArray()) {
            for (JsonNode rule : assertionRules) {
                if (rule.has("type") && "STATUS_CODE".equalsIgnoreCase(rule.get("type").asText())) {
                    if (rule.has("expected")) {
                        return rule.get("expected").asInt();
                    }
                }
            }
        }
        return null;
    }

    private String extractAssertionFailureMessage(JsonNode assertionDetails) {
        if (assertionDetails != null && assertionDetails.isArray()) {
            for (JsonNode detail : assertionDetails) {
                if (detail.has("passed") && !detail.get("passed").asBoolean()) {
                    if (detail.has("message")) {
                        return detail.get("message").asText();
                    }
                }
            }
        }
        return null;
    }
}
