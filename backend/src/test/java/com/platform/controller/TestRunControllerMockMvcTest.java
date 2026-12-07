package com.platform.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.platform.dto.testresult.TestRunResultsResponse;
import com.platform.dto.testrun.TestRunCreateRequest;
import com.platform.dto.testrun.TestRunResponse;
import com.platform.exception.GlobalExceptionHandler;
import com.platform.security.UserPrincipal;
import com.platform.service.TestResultService;
import com.platform.service.TestRunService;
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
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@ExtendWith(MockitoExtension.class)
class TestRunControllerMockMvcTest {

    private MockMvc mockMvc;
    private final ObjectMapper objectMapper = new ObjectMapper();

    @Mock
    private TestRunService testRunService;
    @Mock
    private TestResultService testResultService;

    @InjectMocks
    private TestRunController testRunController;

    private UUID userId;
    private UUID projectId;
    private UUID suiteId;
    private UUID envId;
    private UUID runId;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.standaloneSetup(testRunController)
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();

        userId = UUID.randomUUID();
        projectId = UUID.randomUUID();
        suiteId = UUID.randomUUID();
        envId = UUID.randomUUID();
        runId = UUID.randomUUID();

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
    void createTestRun_bothV1AndStandardRoutes_return201() throws Exception {
        TestRunCreateRequest req = TestRunCreateRequest.builder()
                .projectId(projectId)
                .suiteId(suiteId)
                .environmentId(envId)
                .build();
        TestRunResponse res = TestRunResponse.builder()
                .id(runId)
                .status("RUNNING")
                .totalTests(3)
                .build();

        when(testRunService.createAndTriggerTestRun(any(TestRunCreateRequest.class), eq(userId))).thenReturn(res);

        mockMvc.perform(post("/api/test-runs")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.id").value(runId.toString()));

        mockMvc.perform(post("/api/v1/test-runs")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.status").value("RUNNING"));
    }

    @Test
    void rerunTestRun_returns201() throws Exception {
        UUID newRunId = UUID.randomUUID();
        TestRunResponse res = TestRunResponse.builder().id(newRunId).status("RUNNING").build();
        when(testRunService.rerunTestRun(runId, userId)).thenReturn(res);

        mockMvc.perform(post("/api/test-runs/" + runId + "/rerun"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.id").value(newRunId.toString()));
    }

    @Test
    void getTestRunResults_returns200() throws Exception {
        TestRunResultsResponse res = TestRunResultsResponse.builder()
                .runId(runId)
                .status("COMPLETED")
                .total(2)
                .passed(2)
                .failed(0)
                .passRate(100.0)
                .results(Collections.emptyList())
                .build();
        when(testResultService.getResultsByRunId(runId, userId)).thenReturn(res);

        mockMvc.perform(get("/api/test-runs/" + runId + "/results"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.passRate").value(100.0));
    }
}
