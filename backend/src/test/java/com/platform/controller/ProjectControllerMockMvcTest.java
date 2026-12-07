package com.platform.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.platform.dto.project.ProjectRequest;
import com.platform.dto.project.ProjectResponse;
import com.platform.exception.GlobalExceptionHandler;
import com.platform.exception.ResourceNotFoundException;
import com.platform.security.UserPrincipal;
import com.platform.service.ProjectService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.time.Instant;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@ExtendWith(MockitoExtension.class)
class ProjectControllerMockMvcTest {

    private MockMvc mockMvc;
    private final ObjectMapper objectMapper = new ObjectMapper();

    @Mock
    private ProjectService projectService;

    @InjectMocks
    private ProjectController projectController;

    private UUID userId;
    private UUID projectId;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.standaloneSetup(projectController)
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();

        userId = UUID.randomUUID();
        projectId = UUID.randomUUID();

        UserPrincipal principal = new UserPrincipal(userId, "user@example.com", "pass", "User", Collections.emptyList());
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(principal, null, principal.getAuthorities())
        );
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void createProject_validRequest_returns201() throws Exception {
        ProjectRequest req = new ProjectRequest("Book Store API", "Demo project");
        ProjectResponse res = ProjectResponse.builder()
                .id(projectId)
                .name("Book Store API")
                .description("Demo project")
                .createdBy(userId)
                .createdAt(Instant.now())
                .build();

        when(projectService.createProject(any(ProjectRequest.class), eq(userId))).thenReturn(res);

        mockMvc.perform(post("/api/projects")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.id").value(projectId.toString()))
                .andExpect(jsonPath("$.data.name").value("Book Store API"));
    }

    @Test
    void createProject_blankName_returns400ValidationError() throws Exception {
        ProjectRequest req = new ProjectRequest("   ", "Demo");

        mockMvc.perform(post("/api/projects")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.validationErrors.name").exists());
    }

    @Test
    void getProjects_returns200List() throws Exception {
        ProjectResponse res = ProjectResponse.builder().id(projectId).name("API 1").build();
        when(projectService.getProjects(userId)).thenReturn(List.of(res));

        mockMvc.perform(get("/api/projects"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].name").value("API 1"));
    }

    @Test
    void getProjectById_notFound_returns404() throws Exception {
        when(projectService.getProjectById(projectId, userId))
                .thenThrow(new ResourceNotFoundException("Project not found"));

        mockMvc.perform(get("/api/projects/" + projectId))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error").value("NOT_FOUND"));
    }

    @Test
    void updateAndDeleteProject_returns200() throws Exception {
        ProjectRequest req = new ProjectRequest("Updated Name", "Updated desc");
        ProjectResponse res = ProjectResponse.builder().id(projectId).name("Updated Name").build();
        when(projectService.updateProject(eq(projectId), any(ProjectRequest.class), eq(userId))).thenReturn(res);

        mockMvc.perform(put("/api/projects/" + projectId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.name").value("Updated Name"));

        mockMvc.perform(delete("/api/projects/" + projectId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true));
    }
}
