package com.platform.service;

import com.platform.dto.project.ProjectRequest;
import com.platform.dto.project.ProjectResponse;
import com.platform.entity.ProjectEntity;
import com.platform.entity.ProjectMemberEntity;
import com.platform.exception.ForbiddenException;
import com.platform.exception.ResourceNotFoundException;
import com.platform.repository.EnvironmentRepository;
import com.platform.repository.ProjectMemberRepository;
import com.platform.repository.ProjectRepository;
import com.platform.repository.TestCaseRepository;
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
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ProjectServiceTest {

    @Mock
    private ProjectRepository projectRepository;
    @Mock
    private ProjectMemberRepository projectMemberRepository;
    @Mock
    private EnvironmentRepository environmentRepository;
    @Mock
    private TestSuiteRepository testSuiteRepository;
    @Mock
    private TestCaseRepository testCaseRepository;
    @Mock
    private TestRunRepository testRunRepository;

    private ProjectService projectService;

    private UUID userId;
    private UUID projectId;

    @BeforeEach
    void setUp() {
        projectService = new ProjectService(
                projectRepository,
                projectMemberRepository,
                environmentRepository,
                testSuiteRepository,
                testCaseRepository,
                testRunRepository
        );
        userId = UUID.randomUUID();
        projectId = UUID.randomUUID();
    }

    @Test
    void createProject_success() {
        ProjectRequest request = new ProjectRequest("Book Store API", "Automated Testing Platform");
        ProjectEntity entity = ProjectEntity.builder()
                .id(projectId)
                .name("Book Store API")
                .description("Automated Testing Platform")
                .createdBy(userId)
                .createdAt(Instant.now())
                .updatedAt(Instant.now())
                .build();

        when(projectRepository.save(any(ProjectEntity.class))).thenReturn(entity);
        when(environmentRepository.findByProjectIdOrderByCreatedAtAsc(projectId)).thenReturn(Collections.emptyList());
        when(testSuiteRepository.findByProjectIdOrderByCreatedAtDesc(projectId)).thenReturn(Collections.emptyList());
        when(testCaseRepository.countByProjectId(projectId)).thenReturn(0L);
        when(testRunRepository.countByProjectId(projectId)).thenReturn(0L);

        ProjectResponse response = projectService.createProject(request, userId);

        assertNotNull(response);
        assertEquals(projectId, response.getId());
        assertEquals("Book Store API", response.getName());
        verify(projectMemberRepository).save(any());
    }

    @Test
    void getProjectById_success() {
        ProjectEntity entity = ProjectEntity.builder()
                .id(projectId)
                .name("Book Store API")
                .description("Description")
                .createdBy(userId)
                .createdAt(Instant.now())
                .updatedAt(Instant.now())
                .build();

        when(projectRepository.findById(projectId)).thenReturn(Optional.of(entity));
        when(projectRepository.isAccessibleByUser(projectId, userId)).thenReturn(true);
        when(environmentRepository.findByProjectIdOrderByCreatedAtAsc(projectId)).thenReturn(Collections.emptyList());
        when(testSuiteRepository.findByProjectIdOrderByCreatedAtDesc(projectId)).thenReturn(Collections.emptyList());

        ProjectResponse response = projectService.getProjectById(projectId, userId);

        assertNotNull(response);
        assertEquals(projectId, response.getId());
    }

    @Test
    void getProjectById_notFound() {
        when(projectRepository.findById(projectId)).thenReturn(Optional.empty());

        assertThrows(ResourceNotFoundException.class, () -> projectService.getProjectById(projectId, userId));
    }

    @Test
    void getProjectById_forbidden() {
        ProjectEntity entity = ProjectEntity.builder()
                .id(projectId)
                .name("Secret API")
                .createdBy(UUID.randomUUID())
                .build();

        when(projectRepository.findById(projectId)).thenReturn(Optional.of(entity));
        when(projectRepository.isAccessibleByUser(projectId, userId)).thenReturn(false);

        assertThrows(ForbiddenException.class, () -> projectService.getProjectById(projectId, userId));
    }

    @Test
    void requireWriteAccess_blocksViewerAndAllowsMember() {
        UUID ownerId = UUID.randomUUID();
        UUID viewerId = UUID.randomUUID();
        UUID memberId = UUID.randomUUID();
        ProjectEntity entity = ProjectEntity.builder()
                .id(projectId)
                .name("RBAC Project")
                .createdBy(ownerId)
                .build();

        when(projectRepository.findById(projectId)).thenReturn(Optional.of(entity));
        when(projectRepository.isAccessibleByUser(projectId, viewerId)).thenReturn(true);
        when(projectRepository.isAccessibleByUser(projectId, memberId)).thenReturn(true);
        when(projectMemberRepository.findByProjectIdAndUserId(projectId, viewerId))
                .thenReturn(Optional.of(ProjectMemberEntity.builder().role("VIEWER").build()));
        when(projectMemberRepository.findByProjectIdAndUserId(projectId, memberId))
                .thenReturn(Optional.of(ProjectMemberEntity.builder().role("MEMBER").build()));

        assertThrows(ForbiddenException.class, () -> projectService.requireWriteAccess(projectId, viewerId));
        projectService.requireWriteAccess(projectId, memberId);
    }
}
