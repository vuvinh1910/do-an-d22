package com.platform.service;

import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import com.platform.dto.report.ProjectReportResponse;
import com.platform.dto.report.TestRunDetailedReportResponse;
import com.platform.entity.EnvironmentEntity;
import com.platform.entity.ProjectEntity;
import com.platform.entity.TestResultEntity;
import com.platform.entity.TestRunEntity;
import com.platform.entity.TestSuiteEntity;
import com.platform.repository.EnvironmentRepository;
import com.platform.repository.ProjectRepository;
import com.platform.repository.TestCaseRepository;
import com.platform.repository.TestResultRepository;
import com.platform.repository.TestRunRepository;
import com.platform.repository.TestSuiteRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ReportServiceTest {

    @Mock
    private ProjectService projectService;
    @Mock
    private TestRunService testRunService;
    @Mock
    private ProjectRepository projectRepository;
    @Mock
    private TestRunRepository testRunRepository;
    @Mock
    private TestResultRepository testResultRepository;
    @Mock
    private EnvironmentRepository environmentRepository;
    @Mock
    private TestSuiteRepository testSuiteRepository;
    @Mock
    private TestCaseRepository testCaseRepository;

    private ReportService reportService;

    private UUID userId;
    private UUID projectId;
    private UUID runId;
    private UUID envId;
    private UUID suiteId;

    @BeforeEach
    void setUp() {
        reportService = new ReportService(
                projectService,
                testRunService,
                projectRepository,
                testRunRepository,
                testResultRepository,
                environmentRepository,
                testSuiteRepository,
                testCaseRepository
        );
        userId = UUID.randomUUID();
        projectId = UUID.randomUUID();
        runId = UUID.randomUUID();
        envId = UUID.randomUUID();
        suiteId = UUID.randomUUID();
    }

    @Test
    void getProjectReport_success() {
        ProjectEntity project = ProjectEntity.builder().id(projectId).name("Main Project").build();
        when(projectService.getAccessibleProject(projectId, userId)).thenReturn(project);

        TestRunEntity run = TestRunEntity.builder()
                .id(runId)
                .projectId(projectId)
                .environmentId(envId)
                .suiteId(suiteId)
                .status("COMPLETED")
                .totalTests(10)
                .passedTests(8)
                .failedTests(2)
                .durationMs(1500L)
                .createdAt(Instant.now())
                .build();

        when(testRunRepository.findByProjectIdOrderByCreatedAtDesc(projectId)).thenReturn(List.of(run));
        when(environmentRepository.findById(envId)).thenReturn(Optional.of(EnvironmentEntity.builder().id(envId).name("Dev").build()));
        when(testSuiteRepository.findById(suiteId)).thenReturn(Optional.of(TestSuiteEntity.builder().id(suiteId).name("Smoke").build()));

        ProjectReportResponse report = reportService.getProjectReport(projectId, userId);

        assertNotNull(report);
        assertEquals(projectId, report.getProjectId());
        assertEquals(1, report.getTotalRuns());
        assertEquals(10, report.getTotalTestsExecuted());
        assertEquals(8, report.getTotalPassed());
        assertEquals(2, report.getTotalFailed());
        assertEquals(80.0, report.getOverallPassRate());
    }

    @Test
    void getProjectReport_syncsInFlightRunsBeforeAggregation() {
        ProjectEntity project = ProjectEntity.builder().id(projectId).name("Main Project").build();
        when(projectService.getAccessibleProject(projectId, userId)).thenReturn(project);

        TestRunEntity runningRun = TestRunEntity.builder()
                .id(runId)
                .projectId(projectId)
                .environmentId(envId)
                .suiteId(suiteId)
                .status("RUNNING")
                .totalTests(5)
                .passedTests(0)
                .failedTests(0)
                .durationMs(0L)
                .createdAt(Instant.now())
                .build();

        when(testRunRepository.findByProjectIdOrderByCreatedAtDesc(projectId)).thenReturn(List.of(runningRun));
        when(environmentRepository.findById(envId)).thenReturn(Optional.of(EnvironmentEntity.builder().id(envId).name("Dev").build()));
        when(testSuiteRepository.findById(suiteId)).thenReturn(Optional.of(TestSuiteEntity.builder().id(suiteId).name("Smoke").build()));

        reportService.getProjectReport(projectId, userId);

        verify(testRunService).syncRunStatus(runningRun);
    }

    @Test
    void getTestRunReport_success() {
        TestRunEntity run = TestRunEntity.builder()
                .id(runId)
                .projectId(projectId)
                .environmentId(envId)
                .suiteId(suiteId)
                .status("COMPLETED")
                .totalTests(2)
                .passedTests(1)
                .failedTests(1)
                .durationMs(500L)
                .build();

        ProjectEntity project = ProjectEntity.builder().id(projectId).name("Main Project").build();

        when(testRunRepository.findById(runId)).thenReturn(Optional.of(run));
        when(projectService.getAccessibleProject(projectId, userId)).thenReturn(project);
        when(environmentRepository.findById(envId)).thenReturn(Optional.of(EnvironmentEntity.builder().id(envId).name("Dev").build()));
        when(testSuiteRepository.findById(suiteId)).thenReturn(Optional.of(TestSuiteEntity.builder().id(suiteId).name("Smoke").build()));

        TestResultEntity r1 = TestResultEntity.builder()
                .id(UUID.randomUUID())
                .testRunId(runId)
                .status("PASSED")
                .responseTimeMs(120L)
                .build();

        TestResultEntity r2 = TestResultEntity.builder()
                .id(UUID.randomUUID())
                .testRunId(runId)
                .status("FAILED")
                .responseTimeMs(200L)
                .errorMessage("HTTP status mismatch")
                .build();

        when(testResultRepository.findByTestRunIdOrderByCreatedAtAsc(runId)).thenReturn(List.of(r1, r2));

        TestRunDetailedReportResponse report = reportService.getTestRunReport(runId, userId);

        assertNotNull(report);
        assertEquals(runId, report.getRunId());
        assertEquals(1, report.getPassed());
        assertEquals(1, report.getFailed());
        assertEquals(50.0, report.getPassRate());
        assertEquals(200L, report.getP95ResponseTimeMs());
        assertEquals(200L, report.getP99ResponseTimeMs());
        assertEquals(1, report.getFailedTestCases().size());
        assertEquals(1, report.getEndpointFailureStats().size());
    }
}
