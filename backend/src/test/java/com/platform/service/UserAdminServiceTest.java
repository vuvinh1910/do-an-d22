package com.platform.service;

import com.platform.dto.auth.UserDto;
import com.platform.entity.UserEntity;
import com.platform.exception.BadRequestException;
import com.platform.exception.ForbiddenException;
import com.platform.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class UserAdminServiceTest {

    @Mock
    private UserRepository userRepository;

    private UserAdminService service;
    private UUID adminId;
    private UUID targetId;

    @BeforeEach
    void setUp() {
        service = new UserAdminService(userRepository);
        adminId = UUID.randomUUID();
        targetId = UUID.randomUUID();
    }

    @Test
    void listUsers_nonAdminThrowsForbidden() {
        UserEntity normalUser = UserEntity.builder().id(adminId).role("USER").status("ACTIVE").build();
        when(userRepository.findById(adminId)).thenReturn(Optional.of(normalUser));

        assertThrows(ForbiddenException.class, () -> service.listUsers(adminId));
    }

    @Test
    void listUsers_adminReturnsAllUsers() {
        UserEntity admin = UserEntity.builder().id(adminId).email("admin@demo.local").fullName("Admin").role("ADMIN").status("ACTIVE").build();
        UserEntity user = UserEntity.builder().id(targetId).email("u@demo.local").fullName("User").role("USER").status("LOCKED").build();

        when(userRepository.findById(adminId)).thenReturn(Optional.of(admin));
        when(userRepository.findAllByOrderByCreatedAtDesc()).thenReturn(List.of(admin, user));

        List<UserDto> list = service.listUsers(adminId);

        assertEquals(2, list.size());
        assertEquals("LOCKED", list.get(1).getStatus());
    }

    @Test
    void updateUserStatus_locksTargetUser() {
        UserEntity admin = UserEntity.builder().id(adminId).role("ADMIN").status("ACTIVE").build();
        UserEntity target = UserEntity.builder().id(targetId).email("u@demo.local").fullName("User").role("USER").status("ACTIVE").build();

        when(userRepository.findById(adminId)).thenReturn(Optional.of(admin));
        when(userRepository.findById(targetId)).thenReturn(Optional.of(target));
        when(userRepository.save(any(UserEntity.class))).thenAnswer(inv -> inv.getArgument(0));

        UserDto res = service.updateUserStatus(targetId, "locked", adminId);

        assertEquals("LOCKED", res.getStatus());
    }

    @Test
    void updateUserStatus_selfLockRejected() {
        UserEntity admin = UserEntity.builder().id(adminId).role("ADMIN").status("ACTIVE").build();
        when(userRepository.findById(adminId)).thenReturn(Optional.of(admin));

        assertThrows(BadRequestException.class, () -> service.updateUserStatus(adminId, "LOCKED", adminId));
    }

    @Test
    void updateUserRole_promotesUserAndBlocksSelfDemote() {
        UserEntity admin = UserEntity.builder().id(adminId).role("ADMIN").status("ACTIVE").build();
        UserEntity target = UserEntity.builder().id(targetId).email("u@demo.local").fullName("User").role("USER").status("ACTIVE").build();

        when(userRepository.findById(adminId)).thenReturn(Optional.of(admin));
        when(userRepository.findById(targetId)).thenReturn(Optional.of(target));
        when(userRepository.save(any(UserEntity.class))).thenAnswer(inv -> inv.getArgument(0));

        UserDto promoted = service.updateUserRole(targetId, "admin", adminId);
        assertEquals("ADMIN", promoted.getRole());

        assertThrows(BadRequestException.class, () -> service.updateUserRole(adminId, "USER", adminId));
    }
}
