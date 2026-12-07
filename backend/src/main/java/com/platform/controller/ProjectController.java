package com.platform.controller;

import com.platform.common.ApiResponse;
import com.platform.dto.project.ProjectRequest;
import com.platform.dto.project.ProjectResponse;
import com.platform.security.SecurityUtils;
import com.platform.service.ProjectService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/projects")
public class ProjectController {

    private final ProjectService projectService;

    public ProjectController(ProjectService projectService) {
        this.projectService = projectService;
    }

    @PostMapping
    public ResponseEntity<ApiResponse<ProjectResponse>> createProject(@Valid @RequestBody ProjectRequest request) {
        UUID userId = SecurityUtils.getCurrentUserId();
        ProjectResponse response = projectService.createProject(request, userId);
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.ok("Project created successfully", response));
    }

    @GetMapping
    public ResponseEntity<ApiResponse<List<ProjectResponse>>> getProjects() {
        UUID userId = SecurityUtils.getCurrentUserId();
        List<ProjectResponse> projects = projectService.getProjects(userId);
        return ResponseEntity.ok(ApiResponse.ok(projects));
    }

    @GetMapping("/{id}")
    public ResponseEntity<ApiResponse<ProjectResponse>> getProjectById(@PathVariable UUID id) {
        UUID userId = SecurityUtils.getCurrentUserId();
        ProjectResponse project = projectService.getProjectById(id, userId);
        return ResponseEntity.ok(ApiResponse.ok(project));
    }

    @PutMapping("/{id}")
    public ResponseEntity<ApiResponse<ProjectResponse>> updateProject(
            @PathVariable UUID id,
            @Valid @RequestBody ProjectRequest request
    ) {
        UUID userId = SecurityUtils.getCurrentUserId();
        ProjectResponse updated = projectService.updateProject(id, request, userId);
        return ResponseEntity.ok(ApiResponse.ok("Project updated successfully", updated));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<ApiResponse<Void>> deleteProject(@PathVariable UUID id) {
        UUID userId = SecurityUtils.getCurrentUserId();
        projectService.deleteProject(id, userId);
        return ResponseEntity.ok(ApiResponse.ok("Project deleted successfully", null));
    }
}
