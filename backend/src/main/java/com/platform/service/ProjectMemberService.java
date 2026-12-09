package com.platform.service;

import com.platform.dto.project.ProjectMemberRequest;
import com.platform.dto.project.ProjectMemberResponse;
import com.platform.entity.ProjectEntity;
import com.platform.entity.ProjectMemberEntity;
import com.platform.entity.UserEntity;
import com.platform.exception.BadRequestException;
import com.platform.exception.ConflictException;
import com.platform.exception.ForbiddenException;
import com.platform.exception.ResourceNotFoundException;
import com.platform.repository.ProjectMemberRepository;
import com.platform.repository.UserRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
public class ProjectMemberService {

    private static final Set<String> ASSIGNABLE_ROLES = Set.of("ADMIN", "MEMBER", "VIEWER");

    private final ProjectService projectService;
    private final ProjectMemberRepository projectMemberRepository;
    private final UserRepository userRepository;

    public ProjectMemberService(
            ProjectService projectService,
            ProjectMemberRepository projectMemberRepository,
            UserRepository userRepository
    ) {
        this.projectService = projectService;
        this.projectMemberRepository = projectMemberRepository;
        this.userRepository = userRepository;
    }

    @Transactional(readOnly = true)
    public List<ProjectMemberResponse> getMembers(UUID projectId, UUID currentUserId) {
        projectService.getAccessibleProject(projectId, currentUserId);
        List<ProjectMemberEntity> members = projectMemberRepository.findByProjectId(projectId);
        List<UUID> userIds = members.stream().map(ProjectMemberEntity::getUserId).distinct().collect(Collectors.toList());
        Map<UUID, UserEntity> usersById = userRepository.findAllById(userIds).stream()
                .collect(Collectors.toMap(UserEntity::getId, Function.identity()));

        return members.stream()
                .map(m -> toResponse(m, usersById.get(m.getUserId())))
                .collect(Collectors.toList());
    }

    @Transactional
    public ProjectMemberResponse addMember(UUID projectId, ProjectMemberRequest request, UUID currentUserId) {
        ProjectEntity project = projectService.getAccessibleProject(projectId, currentUserId);
        ensureCanManageMembers(project, currentUserId);

        if (request.getEmail() == null || request.getEmail().isBlank()) {
            throw new BadRequestException("Member email is required");
        }
        String role = normalizeAssignableRole(request.getRole());

        UserEntity targetUser = userRepository.findByEmail(request.getEmail().trim().toLowerCase())
                .orElseThrow(() -> new ResourceNotFoundException("No registered user found with email: " + request.getEmail()));

        if (projectMemberRepository.findByProjectIdAndUserId(projectId, targetUser.getId()).isPresent()) {
            throw new ConflictException("User is already a member of this project");
        }

        ProjectMemberEntity saved = projectMemberRepository.save(ProjectMemberEntity.builder()
                .projectId(projectId)
                .userId(targetUser.getId())
                .role(role)
                .build());

        return toResponse(saved, targetUser);
    }

    @Transactional
    public ProjectMemberResponse updateMemberRole(UUID projectId, UUID memberUserId, String newRole, UUID currentUserId) {
        ProjectEntity project = projectService.getAccessibleProject(projectId, currentUserId);
        ensureCanManageMembers(project, currentUserId);

        if (project.getCreatedBy().equals(memberUserId)) {
            throw new BadRequestException("Cannot change the role of the project owner");
        }
        String role = normalizeAssignableRole(newRole);

        ProjectMemberEntity member = projectMemberRepository.findByProjectIdAndUserId(projectId, memberUserId)
                .orElseThrow(() -> new ResourceNotFoundException("Project member not found"));

        member.setRole(role);
        ProjectMemberEntity saved = projectMemberRepository.save(member);
        UserEntity user = userRepository.findById(memberUserId).orElse(null);
        return toResponse(saved, user);
    }

    @Transactional
    public void removeMember(UUID projectId, UUID memberUserId, UUID currentUserId) {
        ProjectEntity project = projectService.getAccessibleProject(projectId, currentUserId);
        ensureCanManageMembers(project, currentUserId);

        if (project.getCreatedBy().equals(memberUserId)) {
            throw new BadRequestException("Cannot remove the project owner");
        }
        if (projectMemberRepository.findByProjectIdAndUserId(projectId, memberUserId).isEmpty()) {
            throw new ResourceNotFoundException("Project member not found");
        }
        projectMemberRepository.deleteByProjectIdAndUserId(projectId, memberUserId);
    }

    private void ensureCanManageMembers(ProjectEntity project, UUID userId) {
        if (project.getCreatedBy().equals(userId)) {
            return;
        }
        boolean isAdmin = projectMemberRepository.findByProjectIdAndUserId(project.getId(), userId)
                .map(m -> "OWNER".equalsIgnoreCase(m.getRole()) || "ADMIN".equalsIgnoreCase(m.getRole()))
                .orElse(false);
        if (!isAdmin) {
            throw new ForbiddenException("Only project OWNER or ADMIN can manage project members");
        }
    }

    private String normalizeAssignableRole(String rawRole) {
        String normalized = rawRole == null ? "" : rawRole.trim().toUpperCase();
        if (!ASSIGNABLE_ROLES.contains(normalized)) {
            throw new BadRequestException("Invalid role '" + rawRole + "'. Allowed values: ADMIN, MEMBER, VIEWER");
        }
        return normalized;
    }

    private ProjectMemberResponse toResponse(ProjectMemberEntity member, UserEntity user) {
        return ProjectMemberResponse.builder()
                .id(member.getId())
                .projectId(member.getProjectId())
                .userId(member.getUserId())
                .email(user != null ? user.getEmail() : "unknown")
                .fullName(user != null ? user.getFullName() : "Unknown User")
                .role(member.getRole())
                .createdAt(member.getCreatedAt())
                .build();
    }
}
