package com.platform.service;

import com.platform.dto.testresult.TestResultResponse;
import com.platform.dto.testresult.TestRunResultsResponse;
import com.platform.entity.TestCaseEntity;
import com.platform.entity.TestResultEntity;
import com.platform.entity.TestRunEntity;
import com.platform.exception.ResourceNotFoundException;
import com.platform.repository.TestCaseRepository;
import com.platform.repository.TestResultRepository;
import com.platform.repository.TestRunRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
public class TestResultService {

    private final TestResultRepository testResultRepository;
    private final TestRunRepository testRunRepository;
    private final TestCaseRepository testCaseRepository;
    private final ProjectService projectService;
    private final TestRunService testRunService;

    public TestResultService(
            TestResultRepository testResultRepository,
            TestRunRepository testRunRepository,
            TestCaseRepository testCaseRepository,
            ProjectService projectService,
            TestRunService testRunService
    ) {
        this.testResultRepository = testResultRepository;
        this.testRunRepository = testRunRepository;
        this.testCaseRepository = testCaseRepository;
        this.projectService = projectService;
        this.testRunService = testRunService;
    }

    @Transactional
    public TestRunResultsResponse getResultsByRunId(UUID runId, UUID userId) {
        TestRunEntity run = testRunRepository.findById(runId)
                .orElseThrow(() -> new ResourceNotFoundException("TestRun not found with id: " + runId));
        projectService.getAccessibleProject(run.getProjectId(), userId);

        testRunService.syncRunStatus(run);

        List<TestResultEntity> results = testResultRepository.findByTestRunIdOrderByCreatedAtAsc(runId);

        // Preload test case names if available
        List<UUID> caseIds = results.stream()
                .map(TestResultEntity::getTestCaseId)
                .filter(id -> id != null)
                .distinct()
                .collect(Collectors.toList());

        Map<UUID, TestCaseEntity> testCasesById = testCaseRepository.findAllById(caseIds).stream()
                .collect(Collectors.toMap(TestCaseEntity::getId, Function.identity()));

        int passed = 0;
        int failed = 0;
        int skipped = 0;

        List<TestResultResponse> items = results.stream().map(r -> {
            TestCaseEntity tc = r.getTestCaseId() != null ? testCasesById.get(r.getTestCaseId()) : null;
            String caseName = tc != null ? tc.getName() : "TestCase " + (r.getTestCaseId() != null ? r.getTestCaseId().toString().substring(0, 8) : "N/A");
            String testType = tc != null ? tc.getTestType() : "UNKNOWN";

            return TestResultResponse.builder()
                    .id(r.getId())
                    .testRunId(r.getTestRunId())
                    .testCaseId(r.getTestCaseId())
                    .testCaseName(caseName)
                    .testType(testType)
                    .status(r.getStatus())
                    .httpStatus(r.getHttpStatus())
                    .responseTimeMs(r.getResponseTimeMs())
                    .requestSent(r.getRequestSent())
                    .responseReceived(r.getResponseReceived())
                    .assertionDetails(r.getAssertionDetails())
                    .errorMessage(r.getErrorMessage())
                    .createdAt(r.getCreatedAt())
                    .build();
        }).collect(Collectors.toList());

        for (TestResultEntity r : results) {
            if ("PASSED".equalsIgnoreCase(r.getStatus())) {
                passed++;
            } else if ("FAILED".equalsIgnoreCase(r.getStatus()) || "ERROR".equalsIgnoreCase(r.getStatus())) {
                failed++;
            } else if ("SKIPPED".equalsIgnoreCase(r.getStatus())) {
                skipped++;
            }
        }

        int total = run.getTotalTests() != null ? run.getTotalTests() : items.size();
        double passRate = total > 0 ? Math.round(((double) passed / total) * 1000.0) / 10.0 : 0.0;

        return TestRunResultsResponse.builder()
                .runId(runId)
                .status(run.getStatus())
                .total(total)
                .passed(passed)
                .failed(failed)
                .skipped(skipped)
                .passRate(passRate)
                .durationMs(run.getDurationMs() != null ? run.getDurationMs() : 0L)
                .results(items)
                .build();
    }
}
