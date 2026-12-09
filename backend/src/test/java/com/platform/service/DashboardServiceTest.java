package com.platform.service;

import com.platform.dto.dashboard.DashboardMetricsResponse;
import com.platform.entity.ProjectEntity;
import com.platform.entity.TestRunEntity;
import com.platform.repository.EnvironmentRepository;
import com.platform.repository.TestCaseRepository;
import com.platform.repository.TestResultRepository;
import com.platform.repository.TestRunRepository;
import com.platform.repository.TestSuiteRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageRequest;

import java.util.Collections;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class DashboardServiceTest {

    @Mock
    private ProjectService projectService;
    @Mock
    private TestRunService testRunService;
    @Mock
    private TestCaseRepository testCaseRepository;
    @Mock
    private TestRunRepository testRunRepository;
    @Mock
    private TestResultRepository testResultRepository;
    @Mock
    private EnvironmentRepository environmentRepository;
    @Mock
    private TestSuiteRepository testSuiteRepository;

    private DashboardService dashboardService;

    private UUID userId;
    private UUID projectId;

    @BeforeEach
    void setUp() {
        dashboardService = new DashboardService(
                projectService,
                testRunService,
                testCaseRepository,
                testRunRepository,
                testResultRepository,
                environmentRepository,
                testSuiteRepository
        );
        userId = UUID.randomUUID();
        projectId = UUID.randomUUID();
    }

    @Test
    void getDashboardMetrics_success() {
        ProjectEntity project = ProjectEntity.builder().id(projectId).name("Project").build();
        TestRunEntity runningRun = TestRunEntity.builder()
                .id(UUID.randomUUID())
                .projectId(projectId)
                .status("RUNNING")
                .build();

        when(projectService.getAccessibleProject(projectId, userId)).thenReturn(project);
        when(testRunRepository.findByProjectIdAndStatusIn(projectId, List.of("QUEUED", "RUNNING")))
                .thenReturn(List.of(runningRun));
        when(testCaseRepository.countByProjectId(projectId)).thenReturn(50L);
        when(testRunRepository.countByProjectId(projectId)).thenReturn(10L);
        when(testRunRepository.sumPassedTestsByProjectId(projectId)).thenReturn(80L);
        when(testRunRepository.sumFailedTestsByProjectId(projectId)).thenReturn(20L);
        when(testRunRepository.avgDurationMsByProjectId(projectId)).thenReturn(1200.0);
        when(testRunRepository.findByProjectIdOrderByCreatedAtDesc(eq(projectId), any(PageRequest.class)))
                .thenReturn(Collections.emptyList());
        when(testResultRepository.countGroupedByTestType(projectId)).thenReturn(List.of(
                new Object[]{"VALID", 60L},
                new Object[]{"BOUNDARY", 40L}
        ));

        DashboardMetricsResponse response = dashboardService.getDashboardMetrics(projectId, userId);

        assertNotNull(response);
        verify(testRunService).syncRunStatus(runningRun);
        assertEquals(50L, response.getTotalTestCases());
        assertEquals(10L, response.getTotalRuns());
        assertEquals(80L, response.getPassedTests());
        assertEquals(20L, response.getFailedTests());
        assertEquals(80.0, response.getPassRate());
        assertEquals(1200.0, response.getAverageExecutionTime());
        assertEquals(2, response.getTestTypeDistribution().size());
    }
}
