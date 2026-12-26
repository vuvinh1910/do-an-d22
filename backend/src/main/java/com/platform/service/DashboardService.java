package com.platform.service;

import com.platform.dto.dashboard.DashboardMetricsResponse;
import com.platform.dto.dashboard.RecentRunDto;
import com.platform.entity.EnvironmentEntity;
import com.platform.entity.TestRunEntity;
import com.platform.entity.TestSuiteEntity;
import com.platform.repository.EnvironmentRepository;
import com.platform.repository.TestCaseRepository;
import com.platform.repository.TestResultRepository;
import com.platform.repository.TestRunRepository;
import com.platform.repository.TestSuiteRepository;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
public class DashboardService {

    private final ProjectService projectService;
    private final TestRunService testRunService;
    private final TestCaseRepository testCaseRepository;
    private final TestRunRepository testRunRepository;
    private final TestResultRepository testResultRepository;
    private final EnvironmentRepository environmentRepository;
    private final TestSuiteRepository testSuiteRepository;

    public DashboardService(
            ProjectService projectService,
            TestRunService testRunService,
            TestCaseRepository testCaseRepository,
            TestRunRepository testRunRepository,
            TestResultRepository testResultRepository,
            EnvironmentRepository environmentRepository,
            TestSuiteRepository testSuiteRepository
    ) {
        this.projectService = projectService;
        this.testRunService = testRunService;
        this.testCaseRepository = testCaseRepository;
        this.testRunRepository = testRunRepository;
        this.testResultRepository = testResultRepository;
        this.environmentRepository = environmentRepository;
        this.testSuiteRepository = testSuiteRepository;
    }

    @Transactional
    public DashboardMetricsResponse getDashboardMetrics(UUID projectId, UUID userId) {
        projectService.getAccessibleProject(projectId, userId);

        List<TestRunEntity> activeRuns = testRunRepository.findByProjectIdAndStatusIn(
                projectId, List.of("QUEUED", "RUNNING")
        );
        for (TestRunEntity activeRun : activeRuns) {
            testRunService.syncRunStatus(activeRun);
        }

        long totalTestCases = testCaseRepository.countByProjectId(projectId);
        long totalRuns = testRunRepository.countByProjectId(projectId);
        long passedTests = testRunRepository.sumPassedTestsByProjectId(projectId);
        long failedTests = testRunRepository.sumFailedTestsByProjectId(projectId);
        double avgExecutionTime = testRunRepository.avgDurationMsByProjectId(projectId);

        long totalExecuted = passedTests + failedTests;
        double passRate = totalExecuted > 0
                ? Math.round(((double) passedTests / totalExecuted) * 10000.0) / 100.0
                : 0.0;

        List<TestRunEntity> recentEntities = testRunRepository.findByProjectIdOrderByCreatedAtDesc(
                projectId, PageRequest.of(0, 5)
        );

        List<RecentRunDto> recentRuns = new ArrayList<>();
        for (TestRunEntity run : recentEntities) {
            String suiteName = run.getSuiteId() != null
                    ? testSuiteRepository.findById(run.getSuiteId()).map(TestSuiteEntity::getName).orElse("Ad-hoc")
                    : "Ad-hoc";
            String envName = run.getEnvironmentId() != null
                    ? environmentRepository.findById(run.getEnvironmentId()).map(EnvironmentEntity::getName).orElse("Deleted Environment")
                    : "Deleted Environment";

            int total = run.getTotalTests() != null ? run.getTotalTests() : 0;
            int passed = run.getPassedTests() != null ? run.getPassedTests() : 0;
            double runPassRate = total > 0 ? Math.round(((double) passed / total) * 1000.0) / 10.0 : 0.0;

            recentRuns.add(RecentRunDto.builder()
                    .id(run.getId())
                    .suiteName(suiteName)
                    .environmentName(envName)
                    .status(run.getStatus())
                    .total(total)
                    .passed(passed)
                    .failed(run.getFailedTests() != null ? run.getFailedTests() : 0)
                    .passRate(runPassRate)
                    .createdAt(run.getCreatedAt())
                    .build());
        }

        // Test Type Distribution
        Map<String, Long> typeDistribution = new HashMap<>();
        List<Object[]> typeCounts = testResultRepository.countGroupedByTestType(projectId);
        for (Object[] row : typeCounts) {
            if (row != null && row.length == 2 && row[0] != null) {
                typeDistribution.put((String) row[0], ((Number) row[1]).longValue());
            }
        }

        return DashboardMetricsResponse.builder()
                .totalTestCases(totalTestCases)
                .totalRuns(totalRuns)
                .passedTests(passedTests)
                .failedTests(failedTests)
                .passRate(passRate)
                .averageExecutionTime(Math.round(avgExecutionTime * 10.0) / 10.0)
                .recentRuns(recentRuns)
                .testTypeDistribution(typeDistribution)
                .build();
    }
}
