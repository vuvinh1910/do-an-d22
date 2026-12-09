package com.platform.service;

import com.platform.dto.auth.AuthResponse;
import com.platform.dto.auth.ChangePasswordRequest;
import com.platform.dto.auth.LoginRequest;
import com.platform.dto.auth.RegisterRequest;
import com.platform.dto.auth.UpdateProfileRequest;
import com.platform.dto.auth.UserDto;
import com.platform.entity.UserEntity;
import com.platform.exception.BadRequestException;
import com.platform.exception.ConflictException;
import com.platform.exception.ForbiddenException;
import com.platform.exception.UnauthorizedException;
import com.platform.repository.UserRepository;
import com.platform.security.JwtTokenProvider;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AuthServiceTest {

    @Mock
    private UserRepository userRepository;
    @Mock
    private PasswordEncoder passwordEncoder;
    @Mock
    private JwtTokenProvider tokenProvider;

    private AuthService authService;

    @BeforeEach
    void setUp() {
        authService = new AuthService(userRepository, passwordEncoder, tokenProvider);
    }

    @Test
    void register_success() {
        RegisterRequest request = new RegisterRequest("test@example.com", "password123", "Test User");
        UserEntity user = UserEntity.builder()
                .id(UUID.randomUUID())
                .email("test@example.com")
                .fullName("Test User")
                .passwordHash("encoded_pass")
                .role("USER")
                .build();

        when(userRepository.existsByEmail("test@example.com")).thenReturn(false);
        when(passwordEncoder.encode("password123")).thenReturn("encoded_pass");
        when(userRepository.save(any(UserEntity.class))).thenReturn(user);
        when(tokenProvider.generateToken(any())).thenReturn("jwt_token_123");

        AuthResponse response = authService.register(request);

        assertNotNull(response);
        assertEquals("jwt_token_123", response.getToken());
        assertEquals("test@example.com", response.getUser().getEmail());
    }

    @Test
    void register_duplicateEmailThrowsConflict() {
        RegisterRequest request = new RegisterRequest("test@example.com", "password123", "Test User");
        when(userRepository.existsByEmail("test@example.com")).thenReturn(true);

        assertThrows(ConflictException.class, () -> authService.register(request));
    }

    @Test
    void login_success() {
        LoginRequest request = new LoginRequest("test@example.com", "password123");
        UserEntity user = UserEntity.builder()
                .id(UUID.randomUUID())
                .email("test@example.com")
                .fullName("Test User")
                .passwordHash("encoded_pass")
                .role("USER")
                .build();

        when(userRepository.findByEmail("test@example.com")).thenReturn(Optional.of(user));
        when(passwordEncoder.matches("password123", "encoded_pass")).thenReturn(true);
        when(tokenProvider.generateToken(any())).thenReturn("jwt_token_123");

        AuthResponse response = authService.login(request);

        assertNotNull(response);
        assertEquals("jwt_token_123", response.getToken());
    }

    @Test
    void login_wrongPasswordThrowsUnauthorized() {
        LoginRequest request = new LoginRequest("test@example.com", "wrong_pass");
        UserEntity user = UserEntity.builder()
                .id(UUID.randomUUID())
                .email("test@example.com")
                .passwordHash("encoded_pass")
                .build();

        when(userRepository.findByEmail("test@example.com")).thenReturn(Optional.of(user));
        when(passwordEncoder.matches("wrong_pass", "encoded_pass")).thenReturn(false);

        assertThrows(UnauthorizedException.class, () -> authService.login(request));
    }

    @Test
    void login_lockedAccountThrowsForbidden() {
        LoginRequest request = new LoginRequest("locked@example.com", "password123");
        UserEntity user = UserEntity.builder()
                .id(UUID.randomUUID())
                .email("locked@example.com")
                .passwordHash("encoded_pass")
                .role("USER")
                .status("LOCKED")
                .build();

        when(userRepository.findByEmail("locked@example.com")).thenReturn(Optional.of(user));
        when(passwordEncoder.matches("password123", "encoded_pass")).thenReturn(true);

        assertThrows(ForbiddenException.class, () -> authService.login(request));
    }

    @Test
    void login_disabledAccountThrowsForbidden() {
        LoginRequest request = new LoginRequest("disabled@example.com", "password123");
        UserEntity user = UserEntity.builder()
                .id(UUID.randomUUID())
                .email("disabled@example.com")
                .passwordHash("encoded_pass")
                .role("USER")
                .status("DISABLED")
                .build();

        when(userRepository.findByEmail("disabled@example.com")).thenReturn(Optional.of(user));
        when(passwordEncoder.matches("password123", "encoded_pass")).thenReturn(true);

        assertThrows(ForbiddenException.class, () -> authService.login(request));
    }

    @Test
    void updateProfile_success() {
        UUID userId = UUID.randomUUID();
        UserEntity user = UserEntity.builder()
                .id(userId)
                .email("test@example.com")
                .fullName("Old Name")
                .role("USER")
                .status("ACTIVE")
                .build();

        when(userRepository.findById(userId)).thenReturn(Optional.of(user));
        when(userRepository.save(any(UserEntity.class))).thenAnswer(inv -> inv.getArgument(0));

        UserDto updated = authService.updateProfile(userId, new UpdateProfileRequest("New Full Name"));

        assertEquals("New Full Name", updated.getFullName());
        assertEquals("ACTIVE", updated.getStatus());
    }

    @Test
    void changePassword_wrongCurrentPasswordThrowsBadRequest() {
        UUID userId = UUID.randomUUID();
        UserEntity user = UserEntity.builder()
                .id(userId)
                .email("test@example.com")
                .passwordHash("encoded_old")
                .build();

        when(userRepository.findById(userId)).thenReturn(Optional.of(user));
        when(passwordEncoder.matches("wrong", "encoded_old")).thenReturn(false);

        assertThrows(BadRequestException.class,
                () -> authService.changePassword(userId, new ChangePasswordRequest("wrong", "newPass123")));
    }
}
