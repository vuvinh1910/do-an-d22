package com.platform.service;

import com.platform.dto.environment.EnvironmentRequest;
import com.platform.dto.environment.EnvironmentResponse;
import com.platform.entity.EnvironmentEntity;
import com.platform.entity.ProjectEntity;
import com.platform.exception.ConflictException;
import com.platform.exception.ResourceNotFoundException;
import com.platform.repository.EnvironmentRepository;
import com.platform.repository.EnvironmentVariableRepository;
import com.platform.repository.TestRunRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.util.Collections;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class EnvironmentServiceTest {

    @Mock
    private EnvironmentRepository environmentRepository;
    @Mock
    private EnvironmentVariableRepository variableRepository;
    @Mock
    private TestRunRepository testRunRepository;
    @Mock
    private ProjectService projectService;

    private EnvironmentService environmentService;

    private UUID userId;
    private UUID projectId;
    private UUID envId;

    @BeforeEach
    void setUp() {
        environmentService = new EnvironmentService(environmentRepository, variableRepository, testRunRepository, projectService);
        userId = UUID.randomUUID();
        projectId = UUID.randomUUID();
        envId = UUID.randomUUID();
    }

    @Test
    void createEnvironment_success() {
        EnvironmentRequest request = new EnvironmentRequest("Development", "http://localhost:8081", true, true);
        ProjectEntity project = ProjectEntity.builder().id(projectId).name("Project").createdBy(userId).build();
        when(projectService.getAccessibleProject(projectId, userId)).thenReturn(project);

        EnvironmentEntity saved = EnvironmentEntity.builder()
                .id(envId)
                .projectId(projectId)
                .name("Development")
                .baseUrl("http://localhost:8081")
                .isDefault(true)
                .isActive(true)
                .createdAt(Instant.now())
                .updatedAt(Instant.now())
                .build();

        when(environmentRepository.save(any(EnvironmentEntity.class))).thenReturn(saved);
        when(variableRepository.findByEnvironmentIdOrderByKeyAsc(envId)).thenReturn(Collections.emptyList());

        EnvironmentResponse response = environmentService.createEnvironment(projectId, request, userId);

        assertNotNull(response);
        assertEquals(envId, response.getId());
        assertEquals("Development", response.getName());
        assertEquals("http://localhost:8081", response.getBaseUrl());
    }

    @Test
    void getEnvironmentById_notFound() {
        when(environmentRepository.findById(envId)).thenReturn(Optional.empty());

        assertThrows(ResourceNotFoundException.class, () -> environmentService.getEnvironmentById(envId, userId));
    }

    @Test
    void deleteEnvironment_detachesTestRunsAndDeletesCleanly() {
        EnvironmentEntity env = EnvironmentEntity.builder().id(envId).projectId(projectId).name("Dev").build();
        when(environmentRepository.findById(envId)).thenReturn(Optional.of(env));
        when(projectService.getAccessibleProject(projectId, userId))
                .thenReturn(ProjectEntity.builder().id(projectId).build());

        environmentService.deleteEnvironment(envId, userId);

        org.mockito.Mockito.verify(testRunRepository).clearEnvironmentReference(envId);
        org.mockito.Mockito.verify(variableRepository).deleteByEnvironmentId(envId);
        org.mockito.Mockito.verify(environmentRepository).delete(env);
    }
}
