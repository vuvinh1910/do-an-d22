package com.platform.controller;

import com.platform.common.ApiResponse;
import com.platform.dto.admin.UpdateUserRoleRequest;
import com.platform.dto.admin.UpdateUserStatusRequest;
import com.platform.dto.auth.UserDto;
import com.platform.security.SecurityUtils;
import com.platform.service.UserAdminService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/admin/users")
public class UserAdminController {

    private final UserAdminService userAdminService;

    public UserAdminController(UserAdminService userAdminService) {
        this.userAdminService = userAdminService;
    }

    @GetMapping
    public ResponseEntity<ApiResponse<List<UserDto>>> listUsers() {
        UUID adminId = SecurityUtils.getCurrentUserId();
        List<UserDto> users = userAdminService.listUsers(adminId);
        return ResponseEntity.ok(ApiResponse.ok(users));
    }

    @PatchMapping("/{userId}/status")
    public ResponseEntity<ApiResponse<UserDto>> updateUserStatus(
            @PathVariable UUID userId,
            @Valid @RequestBody UpdateUserStatusRequest request
    ) {
        UUID adminId = SecurityUtils.getCurrentUserId();
        UserDto updated = userAdminService.updateUserStatus(userId, request.getStatus(), adminId);
        return ResponseEntity.ok(ApiResponse.ok("Account status updated successfully", updated));
    }

    @PatchMapping("/{userId}/role")
    public ResponseEntity<ApiResponse<UserDto>> updateUserRole(
            @PathVariable UUID userId,
            @Valid @RequestBody UpdateUserRoleRequest request
    ) {
        UUID adminId = SecurityUtils.getCurrentUserId();
        UserDto updated = userAdminService.updateUserRole(userId, request.getRole(), adminId);
        return ResponseEntity.ok(ApiResponse.ok("User role updated successfully", updated));
    }
}
