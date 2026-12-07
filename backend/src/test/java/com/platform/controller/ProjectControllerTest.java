package com.platform.controller;

import com.platform.common.ApiResponse;
import com.platform.dto.project.ProjectRequest;
import com.platform.dto.project.ProjectResponse;
import com.platform.security.UserPrincipal;
import com.platform.service.ProjectService;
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
class ProjectControllerTest {

    @Mock
    private ProjectService projectService;

    @InjectMocks
    private ProjectController projectController;

    private UUID userId;
    private UUID projectId;

    @BeforeEach
    void setUp() {
        userId = UUID.randomUUID();
        projectId = UUID.randomUUID();

        UserPrincipal principal = new UserPrincipal(userId, "test@example.com", "pass", "Test User", Collections.emptyList());
        UsernamePasswordAuthenticationToken auth = new UsernamePasswordAuthenticationToken(principal, null, principal.getAuthorities());
        SecurityContextHolder.getContext().setAuthentication(auth);
    }

    @Test
    void createProject_returnsCreated() {
        ProjectRequest request = new ProjectRequest("Book Store API", "Testing");
        ProjectResponse response = ProjectResponse.builder()
                .id(projectId)
                .name("Book Store API")
                .description("Testing")
                .createdBy(userId)
                .createdAt(Instant.now())
                .build();

        when(projectService.createProject(request, userId)).thenReturn(response);

        ResponseEntity<ApiResponse<ProjectResponse>> result = projectController.createProject(request);

        assertEquals(HttpStatus.CREATED, result.getStatusCode());
        assertNotNull(result.getBody());
        assertEquals("Book Store API", result.getBody().getData().getName());
    }

    @Test
    void getProjects_returnsOk() {
        when(projectService.getProjects(userId)).thenReturn(Collections.emptyList());

        ResponseEntity<ApiResponse<List<ProjectResponse>>> result = projectController.getProjects();

        assertEquals(HttpStatus.OK, result.getStatusCode());
        assertNotNull(result.getBody());
    }

    @Test
    void getProjectById_returnsOk() {
        ProjectResponse response = ProjectResponse.builder().id(projectId).name("API").build();
        when(projectService.getProjectById(projectId, userId)).thenReturn(response);

        ResponseEntity<ApiResponse<ProjectResponse>> result = projectController.getProjectById(projectId);

        assertEquals(HttpStatus.OK, result.getStatusCode());
        assertNotNull(result.getBody());
        assertEquals(projectId, result.getBody().getData().getId());
    }

    @Test
    void deleteProject_returnsOk() {
        ResponseEntity<ApiResponse<Void>> result = projectController.deleteProject(projectId);

        assertEquals(HttpStatus.OK, result.getStatusCode());
        verify(projectService).deleteProject(projectId, userId);
    }
}
