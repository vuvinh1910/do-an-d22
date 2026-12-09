package com.platform.service;

import com.platform.dto.project.ProjectMemberRequest;
import com.platform.dto.project.ProjectMemberResponse;
import com.platform.entity.ProjectEntity;
import com.platform.entity.ProjectMemberEntity;
import com.platform.entity.UserEntity;
import com.platform.exception.BadRequestException;
import com.platform.exception.ConflictException;
import com.platform.exception.ForbiddenException;
import com.platform.repository.ProjectMemberRepository;
import com.platform.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ProjectMemberServiceTest {

    @Mock
    private ProjectService projectService;
    @Mock
    private ProjectMemberRepository projectMemberRepository;
    @Mock
    private UserRepository userRepository;

    private ProjectMemberService service;
    private UUID projectId;
    private UUID ownerId;
    private UUID memberId;

    @BeforeEach
    void setUp() {
        service = new ProjectMemberService(projectService, projectMemberRepository, userRepository);
        projectId = UUID.randomUUID();
        ownerId = UUID.randomUUID();
        memberId = UUID.randomUUID();
    }

    @Test
    void addMember_byOwner_succeeds() {
        ProjectEntity project = ProjectEntity.builder().id(projectId).createdBy(ownerId).build();
        UserEntity user = UserEntity.builder().id(memberId).email("member@example.com").fullName("Member One").build();

        when(projectService.getAccessibleProject(projectId, ownerId)).thenReturn(project);
        when(userRepository.findByEmail("member@example.com")).thenReturn(Optional.of(user));
        when(projectMemberRepository.findByProjectIdAndUserId(projectId, memberId)).thenReturn(Optional.empty());
        when(projectMemberRepository.save(any(ProjectMemberEntity.class))).thenAnswer(inv -> {
            ProjectMemberEntity e = inv.getArgument(0);
            e.setId(UUID.randomUUID());
            return e;
        });

        ProjectMemberResponse resp = service.addMember(
                projectId, ProjectMemberRequest.builder().email("member@example.com").role("ADMIN").build(), ownerId);

        assertEquals("ADMIN", resp.getRole());
        assertEquals("member@example.com", resp.getEmail());
    }

    @Test
    void addMember_duplicateRejected() {
        ProjectEntity project = ProjectEntity.builder().id(projectId).createdBy(ownerId).build();
        UserEntity user = UserEntity.builder().id(memberId).email("dup@example.com").build();

        when(projectService.getAccessibleProject(projectId, ownerId)).thenReturn(project);
        when(userRepository.findByEmail("dup@example.com")).thenReturn(Optional.of(user));
        when(projectMemberRepository.findByProjectIdAndUserId(projectId, memberId))
                .thenReturn(Optional.of(ProjectMemberEntity.builder().build()));

        assertThrows(ConflictException.class, () -> service.addMember(
                projectId, ProjectMemberRequest.builder().email("dup@example.com").role("MEMBER").build(), ownerId));
    }

    @Test
    void addMember_byViewerForbidden() {
        UUID viewerId = UUID.randomUUID();
        ProjectEntity project = ProjectEntity.builder().id(projectId).createdBy(ownerId).build();
        when(projectService.getAccessibleProject(projectId, viewerId)).thenReturn(project);
        when(projectMemberRepository.findByProjectIdAndUserId(projectId, viewerId))
                .thenReturn(Optional.of(ProjectMemberEntity.builder().role("VIEWER").build()));

        assertThrows(ForbiddenException.class, () -> service.addMember(
                projectId, ProjectMemberRequest.builder().email("x@example.com").role("MEMBER").build(), viewerId));
    }

    @Test
    void removeMember_ownerProtected() {
        ProjectEntity project = ProjectEntity.builder().id(projectId).createdBy(ownerId).build();
        when(projectService.getAccessibleProject(projectId, ownerId)).thenReturn(project);

        assertThrows(BadRequestException.class, () -> service.removeMember(projectId, ownerId, ownerId));
    }

    @Test
    void removeMember_validMemberDeleted() {
        ProjectEntity project = ProjectEntity.builder().id(projectId).createdBy(ownerId).build();
        when(projectService.getAccessibleProject(projectId, ownerId)).thenReturn(project);
        when(projectMemberRepository.findByProjectIdAndUserId(projectId, memberId))
                .thenReturn(Optional.of(ProjectMemberEntity.builder().userId(memberId).role("MEMBER").build()));

        service.removeMember(projectId, memberId, ownerId);
        verify(projectMemberRepository).deleteByProjectIdAndUserId(projectId, memberId);
    }
}
