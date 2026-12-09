package com.platform.controller;

import com.platform.common.ApiResponse;
import com.platform.dto.project.ProjectMemberRequest;
import com.platform.dto.project.ProjectMemberResponse;
import com.platform.security.SecurityUtils;
import com.platform.service.ProjectMemberService;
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
@RequestMapping("/api/projects/{projectId}/members")
public class ProjectMemberController {

    private final ProjectMemberService projectMemberService;

    public ProjectMemberController(ProjectMemberService projectMemberService) {
        this.projectMemberService = projectMemberService;
    }

    @GetMapping
    public ResponseEntity<ApiResponse<List<ProjectMemberResponse>>> getMembers(@PathVariable UUID projectId) {
        UUID userId = SecurityUtils.getCurrentUserId();
        return ResponseEntity.ok(ApiResponse.ok(projectMemberService.getMembers(projectId, userId)));
    }

    @PostMapping
    public ResponseEntity<ApiResponse<ProjectMemberResponse>> addMember(
            @PathVariable UUID projectId,
            @Valid @RequestBody ProjectMemberRequest request
    ) {
        UUID userId = SecurityUtils.getCurrentUserId();
        ProjectMemberResponse created = projectMemberService.addMember(projectId, request, userId);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok("Project member added successfully", created));
    }

    @PutMapping("/{memberUserId}")
    public ResponseEntity<ApiResponse<ProjectMemberResponse>> updateRole(
            @PathVariable UUID projectId,
            @PathVariable UUID memberUserId,
            @Valid @RequestBody ProjectMemberRequest request
    ) {
        UUID userId = SecurityUtils.getCurrentUserId();
        ProjectMemberResponse updated = projectMemberService.updateMemberRole(projectId, memberUserId, request.getRole(), userId);
        return ResponseEntity.ok(ApiResponse.ok("Member role updated", updated));
    }

    @DeleteMapping("/{memberUserId}")
    public ResponseEntity<ApiResponse<Void>> removeMember(
            @PathVariable UUID projectId,
            @PathVariable UUID memberUserId
    ) {
        UUID userId = SecurityUtils.getCurrentUserId();
        projectMemberService.removeMember(projectId, memberUserId, userId);
        return ResponseEntity.ok(ApiResponse.ok("Member removed from project", null));
    }
}
