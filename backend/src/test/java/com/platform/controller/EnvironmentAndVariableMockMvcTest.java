package com.platform.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.platform.dto.environment.EnvironmentRequest;
import com.platform.dto.environment.EnvironmentResponse;
import com.platform.dto.variable.EnvironmentVariableRequest;
import com.platform.dto.variable.EnvironmentVariableResponse;
import com.platform.exception.GlobalExceptionHandler;
import com.platform.security.UserPrincipal;
import com.platform.service.EnvironmentService;
import com.platform.service.EnvironmentVariableService;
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

import java.util.Collections;
import java.util.List;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@ExtendWith(MockitoExtension.class)
class EnvironmentAndVariableMockMvcTest {

    private MockMvc envMockMvc;
    private MockMvc varMockMvc;
    private final ObjectMapper objectMapper = new ObjectMapper();

    @Mock
    private EnvironmentService environmentService;
    @Mock
    private EnvironmentVariableService variableService;

    @InjectMocks
    private EnvironmentController environmentController;
    @InjectMocks
    private EnvironmentVariableController variableController;

    private UUID userId;
    private UUID projectId;
    private UUID envId;

    @BeforeEach
    void setUp() {
        envMockMvc = MockMvcBuilders.standaloneSetup(environmentController)
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
        varMockMvc = MockMvcBuilders.standaloneSetup(variableController)
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();

        userId = UUID.randomUUID();
        projectId = UUID.randomUUID();
        envId = UUID.randomUUID();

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
    void createEnvironment_validAndInvalidUrl() throws Exception {
        EnvironmentRequest valid = new EnvironmentRequest("Staging", "https://staging.example.com", true, true);
        EnvironmentResponse res = EnvironmentResponse.builder()
                .id(envId)
                .projectId(projectId)
                .name("Staging")
                .baseUrl("https://staging.example.com")
                .isDefault(true)
                .build();

        when(environmentService.createEnvironment(eq(projectId), any(EnvironmentRequest.class), eq(userId)))
                .thenReturn(res);

        envMockMvc.perform(post("/api/projects/" + projectId + "/environments")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(valid)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.name").value("Staging"));

        EnvironmentRequest invalidUrl = new EnvironmentRequest("Staging", "ftp://invalid", false, true);
        envMockMvc.perform(post("/api/projects/" + projectId + "/environments")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(invalidUrl)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.validationErrors.baseUrl").exists());
    }

    @Test
    void createAndGetVariables_masksSecret() throws Exception {
        EnvironmentVariableRequest req = new EnvironmentVariableRequest("api_key", "super-secret-123", true);
        EnvironmentVariableResponse masked = EnvironmentVariableResponse.builder()
                .id(UUID.randomUUID())
                .environmentId(envId)
                .key("api_key")
                .value("********")
                .isSecret(true)
                .build();

        when(variableService.createVariable(eq(envId), any(EnvironmentVariableRequest.class), eq(userId)))
                .thenReturn(masked);
        when(variableService.getVariablesByEnvironment(envId, userId, false))
                .thenReturn(List.of(masked));

        varMockMvc.perform(post("/api/environments/" + envId + "/variables")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.value").value("********"));

        varMockMvc.perform(get("/api/environments/" + envId + "/variables"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].value").value("********"))
                .andExpect(jsonPath("$.data[0].isSecret").value(true));
    }
}
