package com.platform.controller;

import com.platform.common.ApiResponse;
import com.platform.dto.environment.EnvironmentRequest;
import com.platform.dto.environment.EnvironmentResponse;
import com.platform.security.UserPrincipal;
import com.platform.service.EnvironmentService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.time.Instant;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class EnvironmentControllerTest {

    @Mock
    private EnvironmentService environmentService;

    @InjectMocks
    private EnvironmentController environmentController;

    private UUID userId;
    private UUID projectId;
    private UUID envId;

    @BeforeEach
    void setUp() {
        userId = UUID.randomUUID();
        projectId = UUID.randomUUID();
        envId = UUID.randomUUID();

        UserPrincipal principal = new UserPrincipal(userId, "test@example.com", "pass", "Test User", Collections.emptyList());
        UsernamePasswordAuthenticationToken auth = new UsernamePasswordAuthenticationToken(principal, null, principal.getAuthorities());
        SecurityContextHolder.getContext().setAuthentication(auth);
    }

    @Test
    void createEnvironment_returnsCreated() {
        EnvironmentRequest request = new EnvironmentRequest("Development", "http://localhost:8081", true, true);
        EnvironmentResponse response = EnvironmentResponse.builder()
                .id(envId)
                .projectId(projectId)
                .name("Development")
                .baseUrl("http://localhost:8081")
                .createdAt(Instant.now())
                .build();

        when(environmentService.createEnvironment(projectId, request, userId)).thenReturn(response);

        ResponseEntity<ApiResponse<EnvironmentResponse>> result = environmentController.createEnvironment(projectId, request);

        assertEquals(HttpStatus.CREATED, result.getStatusCode());
        assertNotNull(result.getBody());
        assertEquals("Development", result.getBody().getData().getName());
    }

    @Test
    void getEnvironmentsByProject_returnsOk() {
        when(environmentService.getEnvironmentsByProject(projectId, userId)).thenReturn(Collections.emptyList());

        ResponseEntity<ApiResponse<List<EnvironmentResponse>>> result = environmentController.getEnvironmentsByProject(projectId);

        assertEquals(HttpStatus.OK, result.getStatusCode());
        assertNotNull(result.getBody());
    }
}
