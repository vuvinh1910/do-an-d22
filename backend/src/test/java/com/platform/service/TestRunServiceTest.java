package com.platform.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import com.platform.dto.testcase.TestCaseDto;
import com.platform.dto.testrun.TestRunCreateRequest;
import com.platform.dto.testrun.TestRunResponse;
import com.platform.entity.EnvironmentEntity;
import com.platform.entity.ProjectEntity;
import com.platform.entity.TestResultEntity;
import com.platform.entity.TestRunEntity;
import com.platform.entity.TestSuiteEntity;
import com.platform.exception.BadRequestException;
import com.platform.rabbitmq.JobPublisher;
import com.platform.repository.EnvironmentRepository;
import com.platform.repository.ProjectRepository;
import com.platform.repository.TestResultRepository;
import com.platform.repository.TestRunRepository;
import com.platform.repository.TestSuiteRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class TestRunServiceTest {

    @Mock
    private TestRunRepository testRunRepository;
    @Mock
    private TestResultRepository testResultRepository;
    @Mock
    private ProjectRepository projectRepository;
    @Mock
    private EnvironmentRepository environmentRepository;
    @Mock
    private TestSuiteRepository testSuiteRepository;
    @Mock
    private ProjectService projectService;
    @Mock
    private EnvironmentService environmentService;
    @Mock
    private EnvironmentVariableService variableService;
    @Mock
    private TestSuiteService testSuiteService;
    @Mock
    private JobPublisher jobPublisher;

    private TestRunService testRunService;

    private UUID userId;
    private UUID projectId;
    private UUID suiteId;
    private UUID envId;
    private UUID runId;

    @BeforeEach
    void setUp() {
        testRunService = new TestRunService(
                testRunRepository,
                testResultRepository,
                projectRepository,
                environmentRepository,
                testSuiteRepository,
                projectService,
                environmentService,
                variableService,
                testSuiteService,
                jobPublisher,
                new ObjectMapper()
        );
        userId = UUID.randomUUID();
        projectId = UUID.randomUUID();
        suiteId = UUID.randomUUID();
        envId = UUID.randomUUID();
        runId = UUID.randomUUID();
    }

    @Test
    void createAndTriggerTestRun_success() {
        TestRunCreateRequest request = TestRunCreateRequest.builder()
                .projectId(projectId)
                .suiteId(suiteId)
                .environmentId(envId)
                .build();

        ProjectEntity project = ProjectEntity.builder().id(projectId).name("Main Project").build();
        EnvironmentEntity env = EnvironmentEntity.builder().id(envId).projectId(projectId).name("Dev").baseUrl("http://localhost:8080").build();
        TestSuiteEntity suite = TestSuiteEntity.builder().id(suiteId).projectId(projectId).name("Smoke").build();

        TestCaseDto tc = TestCaseDto.builder()
                .id(UUID.randomUUID())
                .name("Get Health")
                .testType("VALID")
                .orderIndex(1)
                .requestTemplate(JsonNodeFactory.instance.objectNode().put("method", "GET").put("path", "/health"))
                .assertionRules(JsonNodeFactory.instance.arrayNode())
                .build();

        when(projectService.getAccessibleProject(projectId, userId)).thenReturn(project);
        when(environmentService.getAccessibleEnvironment(envId, userId)).thenReturn(env);
        when(testSuiteService.getAccessibleSuite(suiteId, userId)).thenReturn(suite);
        when(testSuiteService.getTestCasesInSuite(suiteId, userId)).thenReturn(List.of(tc));
        when(variableService.getRawVariablesMap(envId)).thenReturn(Map.of());

        TestRunEntity queuedRun = TestRunEntity.builder()
                .id(runId)
                .projectId(projectId)
                .environmentId(envId)
                .suiteId(suiteId)
                .status("QUEUED")
                .totalTests(1)
                .passedTests(0)
                .failedTests(0)
                .skippedTests(0)
                .build();

        TestRunEntity runningRun = TestRunEntity.builder()
                .id(runId)
                .projectId(projectId)
                .environmentId(envId)
                .suiteId(suiteId)
                .status("RUNNING")
                .totalTests(1)
                .passedTests(0)
                .failedTests(0)
                .skippedTests(0)
                .startedAt(Instant.now())
                .build();

        when(testRunRepository.save(any(TestRunEntity.class))).thenReturn(queuedRun, runningRun);

        TestRunResponse response = testRunService.createAndTriggerTestRun(request, userId);

        assertNotNull(response);
        assertEquals(runId, response.getId());
        verify(jobPublisher).publishJob(any());
    }

    @Test
    void createAndTriggerTestRun_emptySuiteThrowsBadRequest() {
        TestRunCreateRequest request = TestRunCreateRequest.builder()
                .projectId(projectId)
                .suiteId(suiteId)
                .environmentId(envId)
                .build();

        ProjectEntity project = ProjectEntity.builder().id(projectId).name("Main Project").build();
        EnvironmentEntity env = EnvironmentEntity.builder().id(envId).projectId(projectId).name("Dev").baseUrl("http://localhost:8080").build();
        TestSuiteEntity suite = TestSuiteEntity.builder().id(suiteId).projectId(projectId).name("Smoke").build();

        when(projectService.getAccessibleProject(projectId, userId)).thenReturn(project);
        when(environmentService.getAccessibleEnvironment(envId, userId)).thenReturn(env);
        when(testSuiteService.getAccessibleSuite(suiteId, userId)).thenReturn(suite);
        when(testSuiteService.getTestCasesInSuite(suiteId, userId)).thenReturn(Collections.emptyList());

        assertThrows(BadRequestException.class, () -> testRunService.createAndTriggerTestRun(request, userId));
    }

    @Test
    void syncRunStatus_updatesToCompleted() {
        TestRunEntity run = TestRunEntity.builder()
                .id(runId)
                .projectId(projectId)
                .environmentId(envId)
                .status("RUNNING")
                .totalTests(2)
                .passedTests(0)
                .failedTests(0)
                .skippedTests(0)
                .startedAt(Instant.now().minusSeconds(5))
                .build();

        TestResultEntity r1 = TestResultEntity.builder()
                .id(UUID.randomUUID())
                .testRunId(runId)
                .status("PASSED")
                .createdAt(Instant.now().minusSeconds(3))
                .build();

        TestResultEntity r2 = TestResultEntity.builder()
                .id(UUID.randomUUID())
                .testRunId(runId)
                .status("PASSED")
                .createdAt(Instant.now())
                .build();

        when(testResultRepository.findByTestRunIdOrderByCreatedAtAsc(runId)).thenReturn(List.of(r1, r2));

        testRunService.syncRunStatus(run);

        assertEquals("COMPLETED", run.getStatus());
        assertEquals(2, run.getPassedTests());
        assertEquals(0, run.getFailedTests());
        verify(testRunRepository).save(run);
    }

    @Test
    void rerunTestRun_success() {
        TestRunEntity existing = TestRunEntity.builder()
                .id(runId)
                .projectId(projectId)
                .environmentId(envId)
                .suiteId(suiteId)
                .status("COMPLETED")
                .build();

        ProjectEntity project = ProjectEntity.builder().id(projectId).name("Main Project").build();
        EnvironmentEntity env = EnvironmentEntity.builder().id(envId).projectId(projectId).name("Dev").baseUrl("http://localhost:8080").build();
        TestSuiteEntity suite = TestSuiteEntity.builder().id(suiteId).projectId(projectId).name("Smoke").build();
        TestCaseDto tc = TestCaseDto.builder()
                .id(UUID.randomUUID())
                .name("Get Health")
                .testType("VALID")
                .orderIndex(1)
                .requestTemplate(JsonNodeFactory.instance.objectNode().put("method", "GET").put("path", "/health"))
                .assertionRules(JsonNodeFactory.instance.arrayNode())
                .build();

        when(testRunRepository.findById(runId)).thenReturn(Optional.of(existing));
        when(projectService.getAccessibleProject(projectId, userId)).thenReturn(project);
        when(environmentService.getAccessibleEnvironment(envId, userId)).thenReturn(env);
        when(testSuiteService.getAccessibleSuite(suiteId, userId)).thenReturn(suite);
        when(testSuiteService.getTestCasesInSuite(suiteId, userId)).thenReturn(List.of(tc));
        when(variableService.getRawVariablesMap(envId)).thenReturn(Map.of());

        UUID newRunId = UUID.randomUUID();
        TestRunEntity newRun = TestRunEntity.builder()
                .id(newRunId)
                .projectId(projectId)
                .environmentId(envId)
                .suiteId(suiteId)
                .status("RUNNING")
                .totalTests(1)
                .startedAt(Instant.now())
                .build();
        when(testRunRepository.save(any(TestRunEntity.class))).thenReturn(newRun);

        TestRunResponse response = testRunService.rerunTestRun(runId, userId);

        assertNotNull(response);
        assertEquals(newRunId, response.getId());
        verify(jobPublisher).publishJob(any());
    }

    @Test
    void createAndTriggerTestRun_filtersInactiveTestCases() {
        TestRunCreateRequest request = TestRunCreateRequest.builder()
                .projectId(projectId)
                .suiteId(suiteId)
                .environmentId(envId)
                .build();

        ProjectEntity project = ProjectEntity.builder().id(projectId).name("Main Project").build();
        EnvironmentEntity env = EnvironmentEntity.builder().id(envId).projectId(projectId).name("Dev").baseUrl("http://localhost:8080").build();
        TestSuiteEntity suite = TestSuiteEntity.builder().id(suiteId).projectId(projectId).name("Smoke").build();

        TestCaseDto activeCase = TestCaseDto.builder()
                .id(UUID.randomUUID())
                .name("Active GET")
                .testType("VALID")
                .isActive(true)
                .requestTemplate(JsonNodeFactory.instance.objectNode().put("method", "GET").put("path", "/ok"))
                .assertionRules(JsonNodeFactory.instance.arrayNode())
                .build();
        TestCaseDto disabledCase = TestCaseDto.builder()
                .id(UUID.randomUUID())
                .name("Disabled GET")
                .testType("VALID")
                .isActive(false)
                .requestTemplate(JsonNodeFactory.instance.objectNode().put("method", "GET").put("path", "/skip"))
                .assertionRules(JsonNodeFactory.instance.arrayNode())
                .build();

        when(projectService.getAccessibleProject(projectId, userId)).thenReturn(project);
        when(environmentService.getAccessibleEnvironment(envId, userId)).thenReturn(env);
        when(testSuiteService.getAccessibleSuite(suiteId, userId)).thenReturn(suite);
        when(testSuiteService.getTestCasesInSuite(suiteId, userId)).thenReturn(List.of(activeCase, disabledCase));
        when(variableService.getRawVariablesMap(envId)).thenReturn(Map.of());
        when(testRunRepository.save(any(TestRunEntity.class))).thenAnswer(inv -> {
            TestRunEntity e = inv.getArgument(0);
            if (e.getId() == null) e.setId(runId);
            return e;
        });

        TestRunResponse response = testRunService.createAndTriggerTestRun(request, userId);

        assertEquals(1, response.getTotalTests());
        verify(jobPublisher).publishJob(any());
    }

    @Test
    void getTestRunById_allowsReadWithoutWriteAccess() {
        TestRunEntity run = TestRunEntity.builder()
                .id(runId)
                .projectId(projectId)
                .environmentId(envId)
                .suiteId(suiteId)
                .status("COMPLETED")
                .totalTests(2)
                .passedTests(2)
                .failedTests(0)
                .build();

        when(testRunRepository.findById(runId)).thenReturn(Optional.of(run));
        when(testResultRepository.findByTestRunIdOrderByCreatedAtAsc(runId)).thenReturn(Collections.emptyList());
        when(projectRepository.findById(projectId)).thenReturn(Optional.of(ProjectEntity.builder().id(projectId).name("P").build()));
        when(environmentRepository.findById(envId)).thenReturn(Optional.of(EnvironmentEntity.builder().id(envId).name("E").build()));
        when(testSuiteRepository.findById(suiteId)).thenReturn(Optional.of(TestSuiteEntity.builder().id(suiteId).name("S").build()));

        TestRunResponse response = testRunService.getTestRunById(runId, userId);

        assertNotNull(response);
        assertEquals(runId, response.getId());
        verify(projectService).getAccessibleProject(projectId, userId);
        verify(projectService, never()).requireWriteAccess(projectId, userId);
    }
}
