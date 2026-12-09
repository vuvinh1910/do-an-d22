package com.platform.service;

import com.platform.dto.environment.EnvironmentRequest;
import com.platform.dto.environment.EnvironmentResponse;
import com.platform.entity.EnvironmentEntity;
import com.platform.exception.ConflictException;
import com.platform.exception.ResourceNotFoundException;
import com.platform.repository.EnvironmentRepository;
import com.platform.repository.EnvironmentVariableRepository;
import com.platform.repository.TestRunRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
public class EnvironmentService {

    private final EnvironmentRepository environmentRepository;
    private final EnvironmentVariableRepository variableRepository;
    private final TestRunRepository testRunRepository;
    private final ProjectService projectService;

    public EnvironmentService(
            EnvironmentRepository environmentRepository,
            EnvironmentVariableRepository variableRepository,
            TestRunRepository testRunRepository,
            ProjectService projectService
    ) {
        this.environmentRepository = environmentRepository;
        this.variableRepository = variableRepository;
        this.testRunRepository = testRunRepository;
        this.projectService = projectService;
    }

    @Transactional
    public EnvironmentResponse createEnvironment(UUID projectId, EnvironmentRequest request, UUID userId) {
        projectService.getAccessibleProject(projectId, userId);
        projectService.requireWriteAccess(projectId, userId);

        if (Boolean.TRUE.equals(request.getIsDefault())) {
            environmentRepository.findByProjectIdAndIsDefaultTrue(projectId)
                    .ifPresent(existingDefault -> {
                        existingDefault.setIsDefault(false);
                        environmentRepository.save(existingDefault);
                    });
        }

        EnvironmentEntity entity = EnvironmentEntity.builder()
                .projectId(projectId)
                .name(request.getName().trim())
                .baseUrl(request.getBaseUrl().trim())
                .isDefault(Boolean.TRUE.equals(request.getIsDefault()))
                .isActive(request.getIsActive() != null ? request.getIsActive() : true)
                .build();

        EnvironmentEntity saved = environmentRepository.save(entity);
        return toResponse(saved);
    }

    @Transactional(readOnly = true)
    public List<EnvironmentResponse> getEnvironmentsByProject(UUID projectId, UUID userId) {
        projectService.getAccessibleProject(projectId, userId);
        List<EnvironmentEntity> envs = environmentRepository.findByProjectIdOrderByCreatedAtAsc(projectId);
        return envs.stream().map(this::toResponse).collect(Collectors.toList());
    }

    @Transactional(readOnly = true)
    public EnvironmentResponse getEnvironmentById(UUID envId, UUID userId) {
        EnvironmentEntity env = getAccessibleEnvironment(envId, userId);
        return toResponse(env);
    }

    @Transactional
    public EnvironmentResponse updateEnvironment(UUID envId, EnvironmentRequest request, UUID userId) {
        EnvironmentEntity env = getAccessibleEnvironment(envId, userId);
        projectService.requireWriteAccess(env.getProjectId(), userId);

        if (Boolean.TRUE.equals(request.getIsDefault()) && !Boolean.TRUE.equals(env.getIsDefault())) {
            environmentRepository.findByProjectIdAndIsDefaultTrue(env.getProjectId())
                    .ifPresent(existingDefault -> {
                        existingDefault.setIsDefault(false);
                        environmentRepository.save(existingDefault);
                    });
        }

        env.setName(request.getName().trim());
        env.setBaseUrl(request.getBaseUrl().trim());
        if (request.getIsDefault() != null) {
            env.setIsDefault(request.getIsDefault());
        }
        if (request.getIsActive() != null) {
            env.setIsActive(request.getIsActive());
        }

        EnvironmentEntity updated = environmentRepository.save(env);
        return toResponse(updated);
    }

    @Transactional
    public void deleteEnvironment(UUID envId, UUID userId) {
        EnvironmentEntity env = getAccessibleEnvironment(envId, userId);
        projectService.requireWriteAccess(env.getProjectId(), userId);
        if (testRunRepository.existsByEnvironmentId(envId)) {
            throw new ConflictException("Cannot delete environment because it is referenced by existing test runs");
        }
        variableRepository.deleteByEnvironmentId(envId);
        environmentRepository.delete(env);
    }

    public EnvironmentEntity getAccessibleEnvironment(UUID envId, UUID userId) {
        EnvironmentEntity env = environmentRepository.findById(envId)
                .orElseThrow(() -> new ResourceNotFoundException("Environment not found with id: " + envId));
        projectService.getAccessibleProject(env.getProjectId(), userId);
        return env;
    }

    private EnvironmentResponse toResponse(EnvironmentEntity entity) {
        int varCount = variableRepository.findByEnvironmentIdOrderByKeyAsc(entity.getId()).size();
        return EnvironmentResponse.builder()
                .id(entity.getId())
                .projectId(entity.getProjectId())
                .name(entity.getName())
                .baseUrl(entity.getBaseUrl())
                .isDefault(entity.getIsDefault())
                .isActive(entity.getIsActive())
                .createdAt(entity.getCreatedAt())
                .updatedAt(entity.getUpdatedAt())
                .totalVariables(varCount)
                .build();
    }
}
