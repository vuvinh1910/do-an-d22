package com.platform.service;

import com.platform.dto.suite.AddTestCaseToSuiteRequest;
import com.platform.dto.suite.TestSuiteRequest;
import com.platform.dto.suite.TestSuiteResponse;
import com.platform.entity.ProjectEntity;
import com.platform.entity.TestCaseEntity;
import com.platform.entity.TestSuiteEntity;
import com.platform.entity.TestSuiteTestCaseEntity;
import com.platform.exception.BadRequestException;
import com.platform.exception.ConflictException;
import com.platform.exception.ResourceNotFoundException;
import com.platform.repository.TestCaseRepository;
import com.platform.repository.TestSuiteRepository;
import com.platform.repository.TestSuiteTestCaseRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class TestSuiteServiceTest {

    @Mock
    private TestSuiteRepository testSuiteRepository;
    @Mock
    private TestSuiteTestCaseRepository suiteTestCaseRepository;
    @Mock
    private TestCaseRepository testCaseRepository;
    @Mock
    private ProjectService projectService;

    private TestSuiteService testSuiteService;

    private UUID userId;
    private UUID projectId;
    private UUID suiteId;
    private UUID testCaseId;

    @BeforeEach
    void setUp() {
        testSuiteService = new TestSuiteService(
                testSuiteRepository,
                suiteTestCaseRepository,
                testCaseRepository,
                projectService
        );
        userId = UUID.randomUUID();
        projectId = UUID.randomUUID();
        suiteId = UUID.randomUUID();
        testCaseId = UUID.randomUUID();
    }

    @Test
    void createSuite_success() {
        TestSuiteRequest request = new TestSuiteRequest("Smoke Suite", "Basic checks");
        ProjectEntity project = ProjectEntity.builder().id(projectId).name("Project").createdBy(userId).build();
        when(projectService.getAccessibleProject(projectId, userId)).thenReturn(project);

        TestSuiteEntity saved = TestSuiteEntity.builder()
                .id(suiteId)
                .projectId(projectId)
                .name("Smoke Suite")
                .description("Basic checks")
                .createdAt(Instant.now())
                .updatedAt(Instant.now())
                .build();

        when(testSuiteRepository.save(any(TestSuiteEntity.class))).thenReturn(saved);
        when(suiteTestCaseRepository.countBySuiteId(suiteId)).thenReturn(0L);

        TestSuiteResponse response = testSuiteService.createSuite(projectId, request, userId);

        assertNotNull(response);
        assertEquals(suiteId, response.getId());
        assertEquals("Smoke Suite", response.getName());
    }

    @Test
    void addTestCaseToSuite_success() {
        TestSuiteEntity suite = TestSuiteEntity.builder().id(suiteId).projectId(projectId).name("Suite").build();
        TestCaseEntity tc = TestCaseEntity.builder().id(testCaseId).projectId(projectId).name("TC1").build();

        when(testSuiteRepository.findById(suiteId)).thenReturn(Optional.of(suite));
        when(projectService.getAccessibleProject(projectId, userId)).thenReturn(ProjectEntity.builder().id(projectId).build());
        when(testCaseRepository.findById(testCaseId)).thenReturn(Optional.of(tc));
        when(suiteTestCaseRepository.existsBySuiteIdAndTestCaseId(suiteId, testCaseId)).thenReturn(false);

        AddTestCaseToSuiteRequest request = new AddTestCaseToSuiteRequest(testCaseId, 1);
        testSuiteService.addTestCaseToSuite(suiteId, request, userId);

        verify(suiteTestCaseRepository).save(any(TestSuiteTestCaseEntity.class));
    }

    @Test
    void addTestCaseToSuite_duplicateThrowsConflict() {
        TestSuiteEntity suite = TestSuiteEntity.builder().id(suiteId).projectId(projectId).name("Suite").build();
        TestCaseEntity tc = TestCaseEntity.builder().id(testCaseId).projectId(projectId).name("TC1").build();

        when(testSuiteRepository.findById(suiteId)).thenReturn(Optional.of(suite));
        when(projectService.getAccessibleProject(projectId, userId)).thenReturn(ProjectEntity.builder().id(projectId).build());
        when(testCaseRepository.findById(testCaseId)).thenReturn(Optional.of(tc));
        when(suiteTestCaseRepository.existsBySuiteIdAndTestCaseId(suiteId, testCaseId)).thenReturn(true);

        AddTestCaseToSuiteRequest request = new AddTestCaseToSuiteRequest(testCaseId, 1);
        assertThrows(ConflictException.class, () -> testSuiteService.addTestCaseToSuite(suiteId, request, userId));
    }

    @Test
    void addTestCaseToSuite_differentProjectThrowsBadRequest() {
        TestSuiteEntity suite = TestSuiteEntity.builder().id(suiteId).projectId(projectId).name("Suite").build();
        TestCaseEntity tc = TestCaseEntity.builder().id(testCaseId).projectId(UUID.randomUUID()).name("TC1").build();

        when(testSuiteRepository.findById(suiteId)).thenReturn(Optional.of(suite));
        when(projectService.getAccessibleProject(projectId, userId)).thenReturn(ProjectEntity.builder().id(projectId).build());
        when(testCaseRepository.findById(testCaseId)).thenReturn(Optional.of(tc));

        AddTestCaseToSuiteRequest request = new AddTestCaseToSuiteRequest(testCaseId, 1);
        assertThrows(BadRequestException.class, () -> testSuiteService.addTestCaseToSuite(suiteId, request, userId));
    }

    @Test
    void removeTestCaseFromSuite_clearsJoinTableAndLegacySuiteId() {
        TestSuiteEntity suite = TestSuiteEntity.builder().id(suiteId).projectId(projectId).name("Suite").build();
        TestCaseEntity tc = TestCaseEntity.builder().id(testCaseId).projectId(projectId).suiteId(suiteId).name("TC1").build();

        when(testSuiteRepository.findById(suiteId)).thenReturn(Optional.of(suite));
        when(projectService.getAccessibleProject(projectId, userId)).thenReturn(ProjectEntity.builder().id(projectId).build());
        when(suiteTestCaseRepository.existsBySuiteIdAndTestCaseId(suiteId, testCaseId)).thenReturn(true);
        when(testCaseRepository.findById(testCaseId)).thenReturn(Optional.of(tc));

        testSuiteService.removeTestCaseFromSuite(suiteId, testCaseId, userId);

        verify(suiteTestCaseRepository).deleteBySuiteIdAndTestCaseId(suiteId, testCaseId);
        verify(testCaseRepository).save(tc);
        assertNull(tc.getSuiteId());
    }
}
