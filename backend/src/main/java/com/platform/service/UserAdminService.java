package com.platform.service;

import com.platform.dto.auth.UserDto;
import com.platform.entity.UserEntity;
import com.platform.exception.BadRequestException;
import com.platform.exception.ForbiddenException;
import com.platform.exception.ResourceNotFoundException;
import com.platform.repository.UserRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
public class UserAdminService {

    private static final Set<String> VALID_STATUSES = Set.of("ACTIVE", "LOCKED", "DISABLED");
    private static final Set<String> VALID_ROLES = Set.of("ADMIN", "USER");

    private final UserRepository userRepository;

    public UserAdminService(UserRepository userRepository) {
        this.userRepository = userRepository;
    }

    @Transactional(readOnly = true)
    public List<UserDto> listUsers(UUID actingAdminId) {
        requireSystemAdmin(actingAdminId);
        return userRepository.findAllByOrderByCreatedAtDesc()
                .stream()
                .map(AuthService::toUserDto)
                .collect(Collectors.toList());
    }

    @Transactional
    public UserDto updateUserStatus(UUID targetUserId, String rawStatus, UUID actingAdminId) {
        requireSystemAdmin(actingAdminId);

        String normalized = rawStatus == null ? "" : rawStatus.trim().toUpperCase();
        if (!VALID_STATUSES.contains(normalized)) {
            throw new BadRequestException("Invalid account status. Allowed values: ACTIVE, LOCKED, DISABLED");
        }

        if (targetUserId.equals(actingAdminId) && !"ACTIVE".equals(normalized)) {
            throw new BadRequestException("You cannot lock or disable your own administrator account");
        }

        UserEntity target = userRepository.findById(targetUserId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found with id: " + targetUserId));
        target.setStatus(normalized);
        UserEntity saved = userRepository.save(target);
        return AuthService.toUserDto(saved);
    }

    @Transactional
    public UserDto updateUserRole(UUID targetUserId, String rawRole, UUID actingAdminId) {
        requireSystemAdmin(actingAdminId);

        String normalized = rawRole == null ? "" : rawRole.trim().toUpperCase();
        if (!VALID_ROLES.contains(normalized)) {
            throw new BadRequestException("Invalid system role. Allowed values: ADMIN, USER");
        }

        if (targetUserId.equals(actingAdminId) && !"ADMIN".equals(normalized)) {
            throw new BadRequestException("You cannot demote your own administrator account");
        }

        UserEntity target = userRepository.findById(targetUserId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found with id: " + targetUserId));
        target.setRole(normalized);
        UserEntity saved = userRepository.save(target);
        return AuthService.toUserDto(saved);
    }

    private void requireSystemAdmin(UUID userId) {
        UserEntity user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found with id: " + userId));
        if (!"ADMIN".equalsIgnoreCase(user.getRole())) {
            throw new ForbiddenException("System administrator privileges (ADMIN role) are required");
        }
    }
}
