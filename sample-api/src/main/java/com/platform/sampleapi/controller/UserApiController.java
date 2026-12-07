package com.platform.sampleapi.controller;

import com.platform.sampleapi.model.UserRequest;
import com.platform.sampleapi.model.UserResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

@RestController
@RequestMapping("/api/v1/users")
@Tag(name = "Users", description = "Sample User Management API for Automated Testing")
public class UserApiController {

    private final Map<UUID, UserResponse> users = new ConcurrentHashMap<>();

    @PostMapping
    @Operation(summary = "Create user", description = "Creates a new user. Enforces minimum age boundary of 18.")
    public ResponseEntity<UserResponse> createUser(@Valid @RequestBody UserRequest request) {
        UUID id = UUID.randomUUID();
        UserResponse response = UserResponse.builder()
                .id(id)
                .username(request.getUsername())
                .email(request.getEmail() != null ? request.getEmail() : request.getUsername() + "@example.com")
                .age(request.getAge())
                .role(request.getRole() != null ? request.getRole() : "MEMBER")
                .createdAt(Instant.now())
                .build();

        users.put(id, response);
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    @GetMapping
    @Operation(summary = "List all users")
    public ResponseEntity<List<UserResponse>> getAllUsers() {
        return ResponseEntity.ok(new ArrayList<>(users.values()));
    }

    @GetMapping("/{id}")
    @Operation(summary = "Get user by ID")
    public ResponseEntity<UserResponse> getUserById(@PathVariable UUID id) {
        UserResponse user = users.get(id);
        if (user == null) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND).build();
        }
        return ResponseEntity.ok(user);
    }

    @DeleteMapping("/{id}")
    @Operation(summary = "Delete user by ID")
    public ResponseEntity<Void> deleteUser(@PathVariable UUID id) {
        if (!users.containsKey(id)) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND).build();
        }
        users.remove(id);
        return ResponseEntity.noContent().build();
    }
}
