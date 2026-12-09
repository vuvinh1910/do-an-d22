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
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
public class ProjectService {

    private final ProjectRepository projectRepository;
    private final ProjectMemberRepository projectMemberRepository;
    private final EnvironmentRepository environmentRepository;
    private final TestSuiteRepository testSuiteRepository;
    private final TestCaseRepository testCaseRepository;
    private final TestRunRepository testRunRepository;

    public ProjectService(
            ProjectRepository projectRepository,
            ProjectMemberRepository projectMemberRepository,
            EnvironmentRepository environmentRepository,
            TestSuiteRepository testSuiteRepository,
            TestCaseRepository testCaseRepository,
            TestRunRepository testRunRepository
    ) {
        this.projectRepository = projectRepository;
        this.projectMemberRepository = projectMemberRepository;
        this.environmentRepository = environmentRepository;
        this.testSuiteRepository = testSuiteRepository;
        this.testCaseRepository = testCaseRepository;
        this.testRunRepository = testRunRepository;
    }

    @Transactional
    public ProjectResponse createProject(ProjectRequest request, UUID userId) {
        ProjectEntity project = ProjectEntity.builder()
                .name(request.getName().trim())
                .description(request.getDescription())
                .createdBy(userId)
                .build();

        ProjectEntity saved = projectRepository.save(project);

        // Also add creator as OWNER in project_members
        ProjectMemberEntity member = ProjectMemberEntity.builder()
                .projectId(saved.getId())
                .userId(userId)
                .role("OWNER")
                .build();
        projectMemberRepository.save(member);

        return toResponse(saved);
    }

    @Transactional(readOnly = true)
    public List<ProjectResponse> getProjects(UUID userId) {
        List<ProjectEntity> projects = projectRepository.findAllAccessibleByUser(userId);
        return projects.stream().map(this::toResponse).collect(Collectors.toList());
    }

    @Transactional(readOnly = true)
    public ProjectResponse getProjectById(UUID projectId, UUID userId) {
        ProjectEntity project = getAccessibleProject(projectId, userId);
        return toResponse(project);
    }

    @Transactional
    public ProjectResponse updateProject(UUID projectId, ProjectRequest request, UUID userId) {
        ProjectEntity project = getAccessibleProject(projectId, userId);
        requireWriteAccess(projectId, userId);

        project.setName(request.getName().trim());
        if (request.getDescription() != null) {
            project.setDescription(request.getDescription());
        }

        ProjectEntity updated = projectRepository.save(project);
        return toResponse(updated);
    }

    @Transactional
    public void deleteProject(UUID projectId, UUID userId) {
        ProjectEntity project = getAccessibleProject(projectId, userId);
        // Only owner/creator can delete
        if (!project.getCreatedBy().equals(userId)) {
            throw new ForbiddenException("Only the project owner can delete this project");
        }
        projectRepository.delete(project);
    }

    public ProjectEntity getAccessibleProject(UUID projectId, UUID userId) {
        ProjectEntity project = projectRepository.findById(projectId)
                .orElseThrow(() -> new ResourceNotFoundException("Project not found with id: " + projectId));

        if (!projectRepository.isAccessibleByUser(projectId, userId)) {
            throw new ForbiddenException("You do not have access to project with id: " + projectId);
        }
        return project;
    }

    /**
     * Enforces that the user has write permissions (OWNER, ADMIN, or MEMBER) on the project.
     * Users with the VIEWER role are restricted to read-only access.
     */
    public void requireWriteAccess(UUID projectId, UUID userId) {
        ProjectEntity project = getAccessibleProject(projectId, userId);
        if (project.getCreatedBy() != null && project.getCreatedBy().equals(userId)) {
            return;
        }
        String role = projectMemberRepository.findByProjectIdAndUserId(projectId, userId)
                .map(ProjectMemberEntity::getRole)
                .orElse("VIEWER");
        if ("VIEWER".equalsIgnoreCase(role)) {
            throw new ForbiddenException("Viewers have read-only access to this project");
        }
    }

    private ProjectResponse toResponse(ProjectEntity entity) {
        int envCount = environmentRepository.findByProjectIdOrderByCreatedAtAsc(entity.getId()).size();
        int suiteCount = testSuiteRepository.findByProjectIdOrderByCreatedAtDesc(entity.getId()).size();
        int testCaseCount = (int) testCaseRepository.countByProjectId(entity.getId());
        int runCount = (int) testRunRepository.countByProjectId(entity.getId());

        return ProjectResponse.builder()
                .id(entity.getId())
                .name(entity.getName())
                .description(entity.getDescription())
                .createdBy(entity.getCreatedBy())
                .createdAt(entity.getCreatedAt())
                .updatedAt(entity.getUpdatedAt())
                .totalEnvironments(envCount)
                .totalSuites(suiteCount)
                .totalTestCases(testCaseCount)
                .totalRuns(runCount)
                .build();
    }
}
