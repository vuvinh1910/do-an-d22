package com.platform.integration;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.platform.dto.auth.RegisterRequest;
import com.platform.dto.environment.EnvironmentRequest;
import com.platform.dto.openapi.ConfigureChainRequest;
import com.platform.dto.openapi.GenerateTestsRequest;
import com.platform.dto.openapi.ImportSpecRequest;
import com.platform.dto.project.ProjectRequest;
import com.platform.dto.testrun.TestRunCreateRequest;
import com.platform.rabbitmq.model.JobPayload;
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

import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Verifies the unified 3-member integration flow:
 * Person 1 (OpenAPI Import + Test Generation + Chaining)
 *   -> Person 3 (Project / Suite / TestRun / API Explorer)
 *   -> Person 2 (RabbitMQ JobPayload contract verification).
 */
@SpringBootTest
@AutoConfigureMockMvc
@TestPropertySource(properties = {
        "spring.datasource.url=jdbc:h2:mem:openapi_3member_e2e;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;NON_KEYWORDS=KEY,VALUE;DB_CLOSE_DELAY=-1",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.datasource.username=sa",
        "spring.datasource.password=",
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "spring.jpa.database-platform=org.hibernate.dialect.H2Dialect",
        "spring.flyway.enabled=false",
        "spring.rabbitmq.listener.simple.auto-startup=false"
})
class OpenApiToPlatformE2EIntegrationTest {

    private static final String SAMPLE_OPENAPI_YAML = """
            openapi: 3.0.3
            info:
              title: Users Demo API
              version: 1.0.0
            paths:
              /api/v1/users:
                post:
                  operationId: createUser
                  summary: Create a user
                  requestBody:
                    required: true
                    content:
                      application/json:
                        schema:
                          type: object
                          required: [username, age]
                          properties:
                            username:
                              type: string
                              minLength: 3
                            age:
                              type: integer
                              minimum: 18
                  responses:
                    '201':
                      description: Created
                      content:
                        application/json:
                          schema:
                            type: object
                            required: [id, username]
                            properties:
                              id:
                                type: string
                              username:
                                type: string
                    '400':
                      description: Bad request
              /api/v1/users/{id}:
                get:
                  operationId: getUserById
                  summary: Get user by id
                  parameters:
                    - name: id
                      in: path
                      required: true
                      schema:
                        type: string
                  responses:
                    '200':
                      description: OK
                      content:
                        application/json:
                          schema:
                            type: object
                            required: [id, username]
                            properties:
                              id:
                                type: string
                              username:
                                type: string
            """;

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @MockBean
    private RabbitTemplate rabbitTemplate;

    @Test
    void importOpenApi_generateIntoSuite_chainSteps_andDispatchWorkerJobPayload() throws Exception {
        // 1. Register user & create project + environment
        MvcResult regRes = mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new RegisterRequest("integrator@example.com", "secret123", "Team Integrator"))))
                .andExpect(status().isCreated())
                .andReturn();
        String token = objectMapper.readTree(regRes.getResponse().getContentAsString()).path("data").path("token").asText();

        MvcResult projRes = mockMvc.perform(post("/api/projects")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new ProjectRequest("Integrated Platform", "3-member E2E"))))
                .andExpect(status().isCreated())
                .andReturn();
        UUID projectId = UUID.fromString(
                objectMapper.readTree(projRes.getResponse().getContentAsString()).path("data").path("id").asText());

        MvcResult envRes = mockMvc.perform(post("/api/projects/" + projectId + "/environments")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new EnvironmentRequest("Sample API Local", "http://localhost:8088", true, true))))
                .andExpect(status().isCreated())
                .andReturn();
        UUID envId = UUID.fromString(
                objectMapper.readTree(envRes.getResponse().getContentAsString()).path("data").path("id").asText());

        // 2. Import OpenAPI YAML via unified controller (Person 1 -> Person 3)
        MvcResult importRes = mockMvc.perform(post("/api/projects/" + projectId + "/specs/import")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new ImportSpecRequest("users-api.yaml", SAMPLE_OPENAPI_YAML))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.spec.title").value("Users Demo API"))
                .andExpect(jsonPath("$.data.operations.length()").value(2))
                .andReturn();

        JsonNode importData = objectMapper.readTree(importRes.getResponse().getContentAsString()).path("data");
        UUID specId = UUID.fromString(importData.path("spec").path("id").asText());

        // 3. Verify Person 3 ApiExplorer sees the imported spec & operations
        mockMvc.perform(get("/api/projects/" + projectId + "/specs")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(1));

        // 4. Generate all test cases for the spec into a new suite (Person 1 -> Person 3)
        MvcResult genRes = mockMvc.perform(post("/api/specs/" + specId + "/generate-tests")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                GenerateTestsRequest.builder().newSuiteName("Auto Users Suite").build())))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.suiteId").isNotEmpty())
                .andExpect(jsonPath("$.data.generatedCount").isNumber())
                .andReturn();

        JsonNode genData = objectMapper.readTree(genRes.getResponse().getContentAsString()).path("data");
        UUID suiteId = UUID.fromString(genData.path("suiteId").asText());
        int generatedCount = genData.path("generatedCount").asInt();
        assertTrue(generatedCount >= 4, "Expected VALID + BOUNDARY/NEGATIVE/MISSING/TYPE_ERROR cases");

        // Verify test cases are visible under Person 3's project test-cases endpoint (project_id synced)
        mockMvc.perform(get("/api/projects/" + projectId + "/test-cases")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(generatedCount));

        // 5. Find VALID POST /api/v1/users and VALID GET /api/v1/users/{id}, then chain them
        UUID createValidId = null;
        UUID getValidId = null;
        for (JsonNode tc : genData.path("testCases")) {
            if ("VALID".equals(tc.path("testType").asText())) {
                String method = tc.path("requestTemplate").path("method").asText();
                String path = tc.path("requestTemplate").path("path").asText();
                if ("POST".equals(method) && "/api/v1/users".equals(path)) {
                    createValidId = UUID.fromString(tc.path("id").asText());
                } else if ("GET".equals(method) && "/api/v1/users/{id}".equals(path)) {
                    getValidId = UUID.fromString(tc.path("id").asText());
                }
            }
        }
        assertNotNull(createValidId);
        assertNotNull(getValidId);

        var chainRequest = ConfigureChainRequest.builder()
                .firstOrderIndex(1)
                .steps(List.of(
                        ConfigureChainRequest.StepRequest.builder()
                                .testCaseId(createValidId)
                                .extractions(List.of(ConfigureChainRequest.ExtractionRequest.builder()
                                        .variableName("createdUserId")
                                        .source("BODY")
                                        .jsonPath("$.id")
                                        .build()))
                                .build(),
                        ConfigureChainRequest.StepRequest.builder()
                                .testCaseId(getValidId)
                                .bindings(Map.of("/pathParams/id", "createdUserId"))
                                .build()
                ))
                .build();

        mockMvc.perform(post("/api/test-cases/chain")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(chainRequest)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(2))
                .andExpect(jsonPath("$.data[0].orderIndex").value(1))
                .andExpect(jsonPath("$.data[0].extractionRules[0].variableName").value("createdUserId"))
                .andExpect(jsonPath("$.data[1].orderIndex").value(2))
                .andExpect(jsonPath("$.data[1].requestTemplate.pathParams.id").value("{{createdUserId}}"));

        // 6. Trigger TestRun and verify published RabbitMQ JobPayload matches Worker contract (Person 2)
        var runReq = TestRunCreateRequest.builder()
                .projectId(projectId)
                .suiteId(suiteId)
                .environmentId(envId)
                .timeoutMs(5000L)
                .maxRetries(1)
                .concurrency(2)
                .stopOnFirstFailure(false)
                .build();

        mockMvc.perform(post("/api/test-runs")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(runReq)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.totalTests").value(generatedCount));

        ArgumentCaptor<JobPayload> payloadCaptor = ArgumentCaptor.forClass(JobPayload.class);
        verify(rabbitTemplate).convertAndSend(eq("test.exchange"), eq("test.execution.key"), payloadCaptor.capture());

        JobPayload dispatched = payloadCaptor.getValue();
        assertNotNull(dispatched);
        assertEquals(projectId, dispatched.getProjectId());
        assertEquals("http://localhost:8088", dispatched.getEnvironment().getBaseUrl());
        assertEquals(generatedCount, dispatched.getTestCases().size());

        // Verify chained extraction and binding made it into the RabbitMQ job payload
        UUID finalCreateId = createValidId;
        UUID finalGetId = getValidId;
        var createPayload = dispatched.getTestCases().stream()
                .filter(tc -> tc.getId().equals(finalCreateId)).findFirst().orElseThrow();
        var getPayload = dispatched.getTestCases().stream()
                .filter(tc -> tc.getId().equals(finalGetId)).findFirst().orElseThrow();

        assertEquals(1, createPayload.getExtractions().size());
        assertEquals("createdUserId", createPayload.getExtractions().get(0).path("variableName").asText());
        assertEquals("{{createdUserId}}", getPayload.getRequest().getPathParams().get("id"));

        // 7. Delete OpenAPI spec and verify cascade cleanup of operations, test cases, and suite memberships
        mockMvc.perform(delete("/api/specs/" + specId)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true));

        mockMvc.perform(get("/api/projects/" + projectId + "/specs")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(0));

        mockMvc.perform(get("/api/projects/" + projectId + "/operations")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(0));

        mockMvc.perform(get("/api/projects/" + projectId + "/test-cases")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(0));

        mockMvc.perform(get("/api/suites/" + suiteId + "/test-cases")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(0));
    }
}
