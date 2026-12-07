package com.platform.integration;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import com.platform.dto.auth.LoginRequest;
import com.platform.dto.auth.RegisterRequest;
import com.platform.dto.environment.EnvironmentRequest;
import com.platform.dto.project.ProjectRequest;
import com.platform.dto.suite.AddTestCaseToSuiteRequest;
import com.platform.dto.suite.TestSuiteRequest;
import com.platform.dto.testcase.CreateTestCaseRequest;
import com.platform.dto.testrun.TestRunCreateRequest;
import com.platform.dto.variable.EnvironmentVariableRequest;
import com.platform.entity.TestResultEntity;
import com.platform.rabbitmq.model.JobPayload;
import com.platform.repository.TestResultRepository;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@TestPropertySource(properties = {
        "spring.datasource.url=jdbc:h2:mem:platform_e2e;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;NON_KEYWORDS=KEY,VALUE;DB_CLOSE_DELAY=-1",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.datasource.username=sa",
        "spring.datasource.password=",
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "spring.jpa.database-platform=org.hibernate.dialect.H2Dialect",
        "spring.flyway.enabled=false",
        "spring.rabbitmq.listener.simple.auto-startup=false"
})
class PlatformE2EIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private TestResultRepository testResultRepository;

    @MockBean
    private RabbitTemplate rabbitTemplate;

    @Test
    void fullPlatformLifecycle_registerProjectEnvSuiteRunResultDashboardReport() throws Exception {
        // 1. Register User A & Login
        RegisterRequest regA = new RegisterRequest("alice@example.com", "secret123", "Alice Tester");
        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(regA)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.token").isNotEmpty());

        LoginRequest loginA = new LoginRequest("alice@example.com", "secret123");
        MvcResult loginResult = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(loginA)))
                .andExpect(status().isOk())
                .andReturn();

        String tokenA = objectMapper.readTree(loginResult.getResponse().getContentAsString())
                .path("data").path("token").asText();

        // 2. Register User B (to verify ownership isolation later)
        RegisterRequest regB = new RegisterRequest("bob@example.com", "secret123", "Bob Other");
        MvcResult regBResult = mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(regB)))
                .andExpect(status().isCreated())
                .andReturn();
        String tokenB = objectMapper.readTree(regBResult.getResponse().getContentAsString())
                .path("data").path("token").asText();

        // 3. Create Project
        ProjectRequest projectReq = new ProjectRequest("Demo Store API", "Integration test project");
        MvcResult projRes = mockMvc.perform(post("/api/projects")
                        .header("Authorization", "Bearer " + tokenA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(projectReq)))
                .andExpect(status().isCreated())
                .andReturn();
        String projectId = objectMapper.readTree(projRes.getResponse().getContentAsString())
                .path("data").path("id").asText();

        // Verify User B cannot access User A's project
        mockMvc.perform(get("/api/projects/" + projectId)
                        .header("Authorization", "Bearer " + tokenB))
                .andExpect(status().isForbidden());

        // 4. Create Environment + Secret Variable
        EnvironmentRequest envReq = new EnvironmentRequest("Local Sample API", "http://localhost:8088", true, true);
        MvcResult envRes = mockMvc.perform(post("/api/projects/" + projectId + "/environments")
                        .header("Authorization", "Bearer " + tokenA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(envReq)))
                .andExpect(status().isCreated())
                .andReturn();
        String envId = objectMapper.readTree(envRes.getResponse().getContentAsString())
                .path("data").path("id").asText();

        EnvironmentVariableRequest varReq = new EnvironmentVariableRequest("api_token", "real-secret-token", true);
        mockMvc.perform(post("/api/environments/" + envId + "/variables")
                        .header("Authorization", "Bearer " + tokenA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(varReq)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.value").value("********"));

        // 5. Create TestCase & Suite, attach TestCase
        var reqTpl = JsonNodeFactory.instance.objectNode()
                .put("method", "POST")
                .put("path", "/api/v1/products");
        var rules = JsonNodeFactory.instance.arrayNode();
        rules.add(JsonNodeFactory.instance.objectNode()
                .put("id", "rule-1")
                .put("type", "STATUS_CODE")
                .put("expected", 400));

        CreateTestCaseRequest tcReq = CreateTestCaseRequest.builder()
                .name("Create product with negative price returns 400")
                .testType("BOUNDARY")
                .requestTemplate(reqTpl)
                .assertionRules(rules)
                .orderIndex(1)
                .build();

        MvcResult tcRes = mockMvc.perform(post("/api/projects/" + projectId + "/test-cases")
                        .header("Authorization", "Bearer " + tokenA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(tcReq)))
                .andExpect(status().isCreated())
                .andReturn();
        String testCaseId = objectMapper.readTree(tcRes.getResponse().getContentAsString())
                .path("data").path("id").asText();

        TestSuiteRequest suiteReq = new TestSuiteRequest("Smoke Suite", "Critical API checks");
        MvcResult suiteRes = mockMvc.perform(post("/api/projects/" + projectId + "/suites")
                        .header("Authorization", "Bearer " + tokenA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(suiteReq)))
                .andExpect(status().isCreated())
                .andReturn();
        String suiteId = objectMapper.readTree(suiteRes.getResponse().getContentAsString())
                .path("data").path("id").asText();

        AddTestCaseToSuiteRequest addReq = new AddTestCaseToSuiteRequest(UUID.fromString(testCaseId), 1);
        mockMvc.perform(post("/api/suites/" + suiteId + "/test-cases")
                        .header("Authorization", "Bearer " + tokenA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(addReq)))
                .andExpect(status().isCreated());

        // 6. Trigger Test Run & verify RabbitMQ payload contains raw secret variable
        TestRunCreateRequest runReq = TestRunCreateRequest.builder()
                .projectId(UUID.fromString(projectId))
                .suiteId(UUID.fromString(suiteId))
                .environmentId(UUID.fromString(envId))
                .build();

        MvcResult runRes = mockMvc.perform(post("/api/test-runs")
                        .header("Authorization", "Bearer " + tokenA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(runReq)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.status").value("RUNNING"))
                .andReturn();
        String runId = objectMapper.readTree(runRes.getResponse().getContentAsString())
                .path("data").path("id").asText();

        ArgumentCaptor<JobPayload> payloadCaptor = ArgumentCaptor.forClass(JobPayload.class);
        verify(rabbitTemplate).convertAndSend(eq("test.exchange"), eq("test.execution.key"), payloadCaptor.capture());
        JobPayload publishedJob = payloadCaptor.getValue();
        assertNotNull(publishedJob);
        assertEquals("real-secret-token", publishedJob.getEnvironment().getVariables().get("api_token"));

        // 7. Simulate Worker writing FAILED result to test_results table
        JsonNode assertionDetails = JsonNodeFactory.instance.arrayNode().add(
                JsonNodeFactory.instance.objectNode()
                        .put("ruleId", "rule-1")
                        .put("type", "STATUS_CODE")
                        .put("passed", false)
                        .put("expected", 400)
                        .put("actual", 201)
                        .put("message", "Expected HTTP 400 but received 201")
        );

        testResultRepository.saveAndFlush(TestResultEntity.builder()
                .testRunId(UUID.fromString(runId))
                .testCaseId(UUID.fromString(testCaseId))
                .status("FAILED")
                .httpStatus(201)
                .responseTimeMs(85L)
                .assertionDetails(assertionDetails)
                .errorMessage("Status code mismatch")
                .build());

        // 8. Verify Results API auto-syncs TestRun to FAILED and returns full details
        mockMvc.perform(get("/api/test-runs/" + runId + "/results")
                        .header("Authorization", "Bearer " + tokenA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("FAILED"))
                .andExpect(jsonPath("$.data.total").value(1))
                .andExpect(jsonPath("$.data.failed").value(1))
                .andExpect(jsonPath("$.data.results[0].httpStatus").value(201));

        // 9. Verify Dashboard & Report APIs
        mockMvc.perform(get("/api/projects/" + projectId + "/dashboard")
                        .header("Authorization", "Bearer " + tokenA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalTestCases").value(1))
                .andExpect(jsonPath("$.data.totalRuns").value(1))
                .andExpect(jsonPath("$.data.failedTests").value(1));

        mockMvc.perform(get("/api/test-runs/" + runId + "/report")
                        .header("Authorization", "Bearer " + tokenA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.p95ResponseTimeMs").value(85))
                .andExpect(jsonPath("$.data.p99ResponseTimeMs").value(85))
                .andExpect(jsonPath("$.data.errorCategoryDistribution.STATUS_MISMATCH").value(1))
                .andExpect(jsonPath("$.data.endpointFailureStats[0].endpoint").value("POST /api/v1/products"));
    }
}
