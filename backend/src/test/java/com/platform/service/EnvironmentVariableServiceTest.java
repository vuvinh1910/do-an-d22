package com.platform.service;

import com.platform.dto.variable.EnvironmentVariableResponse;
import com.platform.entity.EnvironmentEntity;
import com.platform.entity.EnvironmentVariableEntity;
import com.platform.exception.ForbiddenException;
import com.platform.repository.EnvironmentVariableRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class EnvironmentVariableServiceTest {

    @Mock
    private EnvironmentVariableRepository variableRepository;
    @Mock
    private EnvironmentService environmentService;
    @Mock
    private ProjectService projectService;

    private EnvironmentVariableService service;

    @BeforeEach
    void setUp() {
        service = new EnvironmentVariableService(variableRepository, environmentService, projectService);
    }

    @Test
    void getVariablesByEnvironment_maskedAllowsViewer() {
        UUID projectId = UUID.randomUUID();
        UUID envId = UUID.randomUUID();
        UUID viewerId = UUID.randomUUID();

        EnvironmentEntity env = EnvironmentEntity.builder().id(envId).projectId(projectId).name("Dev").build();
        EnvironmentVariableEntity secret = EnvironmentVariableEntity.builder()
                .id(UUID.randomUUID())
                .environmentId(envId)
                .key("API_TOKEN")
                .value("top-secret-123")
                .isSecret(true)
                .build();

        when(environmentService.getAccessibleEnvironment(envId, viewerId)).thenReturn(env);
        when(variableRepository.findByEnvironmentIdOrderByKeyAsc(envId)).thenReturn(List.of(secret));

        List<EnvironmentVariableResponse> res = service.getVariablesByEnvironment(envId, viewerId, false);

        assertEquals(1, res.size());
        assertEquals("********", res.get(0).getValue());
        verify(projectService, never()).requireWriteAccess(projectId, viewerId);
    }

    @Test
    void getVariablesByEnvironment_revealSecretsBlocksViewer() {
        UUID projectId = UUID.randomUUID();
        UUID envId = UUID.randomUUID();
        UUID viewerId = UUID.randomUUID();

        EnvironmentEntity env = EnvironmentEntity.builder().id(envId).projectId(projectId).name("Dev").build();
        when(environmentService.getAccessibleEnvironment(envId, viewerId)).thenReturn(env);
        doThrow(new ForbiddenException("Viewers have read-only access"))
                .when(projectService).requireWriteAccess(projectId, viewerId);

        assertThrows(ForbiddenException.class, () -> service.getVariablesByEnvironment(envId, viewerId, true));
    }
}
