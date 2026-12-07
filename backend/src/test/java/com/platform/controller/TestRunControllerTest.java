package com.platform.controller;

import com.platform.common.ApiResponse;
import com.platform.dto.testresult.TestRunResultsResponse;
import com.platform.dto.testrun.TestRunCreateRequest;
import com.platform.dto.testrun.TestRunResponse;
import com.platform.security.UserPrincipal;
import com.platform.service.TestResultService;
import com.platform.service.TestRunService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.time.Instant;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class TestRunControllerTest {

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
        userId = UUID.randomUUID();
        projectId = UUID.randomUUID();
        suiteId = UUID.randomUUID();
        envId = UUID.randomUUID();
        runId = UUID.randomUUID();

        UserPrincipal principal = new UserPrincipal(userId, "test@example.com", "pass", "Test User", Collections.emptyList());
        UsernamePasswordAuthenticationToken auth = new UsernamePasswordAuthenticationToken(principal, null, principal.getAuthorities());
        SecurityContextHolder.getContext().setAuthentication(auth);
    }

    @Test
    void createTestRun_returnsCreated() {
        TestRunCreateRequest request = TestRunCreateRequest.builder()
                .projectId(projectId)
                .suiteId(suiteId)
                .environmentId(envId)
                .build();

        TestRunResponse response = TestRunResponse.builder()
                .id(runId)
                .projectId(projectId)
                .suiteId(suiteId)
                .environmentId(envId)
                .status("RUNNING")
                .createdAt(Instant.now())
                .build();

        when(testRunService.createAndTriggerTestRun(request, userId)).thenReturn(response);

        ResponseEntity<ApiResponse<TestRunResponse>> result = testRunController.createTestRun(request);

        assertEquals(HttpStatus.CREATED, result.getStatusCode());
        assertNotNull(result.getBody());
        assertEquals("RUNNING", result.getBody().getData().getStatus());
    }

    @Test
    void getTestRunResults_returnsOk() {
        TestRunResultsResponse resultsResponse = TestRunResultsResponse.builder()
                .runId(runId)
                .status("COMPLETED")
                .total(5)
                .passed(5)
                .failed(0)
                .results(Collections.emptyList())
                .build();

        when(testResultService.getResultsByRunId(runId, userId)).thenReturn(resultsResponse);

        ResponseEntity<ApiResponse<TestRunResultsResponse>> result = testRunController.getTestRunResults(runId);

        assertEquals(HttpStatus.OK, result.getStatusCode());
        assertNotNull(result.getBody());
        assertEquals("COMPLETED", result.getBody().getData().getStatus());
    }

    @Test
    void cancelTestRun_returnsOk() {
        TestRunResponse response = TestRunResponse.builder()
                .id(runId)
                .status("CANCELLED")
                .build();

        when(testRunService.cancelTestRun(runId, userId)).thenReturn(response);

        ResponseEntity<ApiResponse<TestRunResponse>> result = testRunController.cancelTestRun(runId);

        assertEquals(HttpStatus.OK, result.getStatusCode());
        assertNotNull(result.getBody());
        assertEquals("CANCELLED", result.getBody().getData().getStatus());
    }
}
