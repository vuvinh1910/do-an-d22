package com.platform.testgenerator;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.platform.openapi.ApiOperation;
import com.platform.openapi.ApiOperationRepository;
import com.platform.openapi.ApiSpec;
import com.platform.openapi.ApiSpecRepository;
import com.platform.openapi.OpenApiImportService;
import com.platform.openapi.OpenApiParserService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;
import java.util.UUID;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class TestGeneratorServiceTest {
    private static final ObjectMapper JSON = new ObjectMapper();
    @Mock
    private ApiOperationRepository operations;
    @Mock
    private TestCaseRepository cases;

    @Test
    void generatesWorkerCompatibleHappyPathAndValidatesItsBody() throws Exception {
        UUID id = UUID.randomUUID();
        var operation = mock(ApiOperation.class);
        JsonNode requestSchema = JSON.readTree("""
                {"type":"object","required":["email","id","age","role","serverId"],"properties":{
                  "email":{"type":"string","format":"email"}, "id":{"type":"string","format":"uuid"},
                  "age":{"type":"integer","minimum":18,"exclusiveMinimum":true,"maximum":20},
                  "role":{"type":"string","enum":["MEMBER"]}, "serverId":{"type":"string","readOnly":true}
                }}
                """);
        when(operations.findById(id)).thenReturn(Optional.of(operation));
        when(operation.getMethod()).thenReturn("POST");
        when(operation.getPath()).thenReturn("/users/{id}");
        when(operation.getOperationId()).thenReturn("createUser");
        when(operation.getRequestSchema()).thenReturn(requestSchema);
        when(operation.getRequestMediaType()).thenReturn("application/vnd.users+json");
        when(operation.getParameters()).thenReturn(JSON.readTree("""
                [{"name":"id","in":"path","required":true,"schema":{"type":"integer","minimum":1}},
                 {"name":"limit","in":"query","required":true,"schema":{"type":"integer","minimum":2}}]
                """));
        when(operation.getSecurity()).thenReturn(JSON.readTree("[{\"bearer\":{\"type\":\"http\",\"scheme\":\"bearer\"}}]"));
        when(operation.getResponsesSchema()).thenReturn(JSON.readTree("""
                {"201":{"$ref":"#/definitions/openapi0","definitions":{"openapi0":{
                  "type":"object","properties":{"id":{"type":"string","nullable":true}}}}},"400":null}
                """));
        when(cases.save(any(TestCaseEntity.class))).thenAnswer(call -> call.getArgument(0));

        var dto = new TestGeneratorService(operations, cases).generateValid(id, null, 1);

        assertThat(dto.operationId()).isEqualTo("createUser");
        assertThat(dto.testType()).isEqualTo(TestType.VALID);
        assertThat(dto.orderIndex()).isEqualTo(1);
        assertThat(dto.request().at("/headers/Authorization").asText()).isEqualTo("Bearer {{auth_token}}");
        assertThat(dto.request().at("/headers/Content-Type").asText()).isEqualTo("application/vnd.users+json");
        assertThat(dto.request().at("/pathParams/id").asText()).isEqualTo("1");
        assertThat(dto.request().at("/queryParams/limit").isIntegralNumber()).isTrue();
        assertThat(dto.request().at("/body/age").asInt()).isEqualTo(19);
        assertThat(dto.request().at("/body/serverId").isMissingNode()).isTrue();
        assertThat(Draft7Schema.validator(Draft7Schema.convert(requestSchema, true)).validate(dto.request().path("body")))
                .isEmpty();
        assertThat(dto.assertions().at("/0/expected").asInt()).isEqualTo(201);
        assertThat(dto.assertions().at("/1/expectedSchema/properties/id/type/1").asText()).isEqualTo("null");
        assertThat(dto.extractions().isArray()).isTrue();
    }

    @Test
    void generatesValuesForRequiredStringPatternsAndLengthConstraints() throws Exception {
        UUID id = UUID.randomUUID();
        var operation = mock(ApiOperation.class);
        JsonNode schema = JSON.readTree("""
                {"type":"object","required":["postalCode","region"],"properties":{
                  "postalCode":{"type":"string","pattern":"^[0-9]{5}$"},
                  "region":{"type":"string","pattern":"^[A-Z]+$","minLength":3,"maxLength":3}
                }}
                """);
        when(operations.findById(id)).thenReturn(Optional.of(operation));
        when(operation.getMethod()).thenReturn("POST");
        when(operation.getPath()).thenReturn("/addresses");
        when(operation.getRequestSchema()).thenReturn(schema);
        when(cases.save(any(TestCaseEntity.class))).thenAnswer(call -> call.getArgument(0));

        var valid = new TestGeneratorService(operations, cases).generateValid(id, null, 0);
        JsonNode body = valid.request().path("body");

        assertThat(body.path("postalCode").asText()).matches("[0-9]{5}");
        assertThat(body.path("region").asText()).matches("[A-Z]{3}");
        assertThat(Draft7Schema.validator(Draft7Schema.convert(schema, true)).validate(body)).isEmpty();
    }

    @Test
    void refusesToPersistAnInvalidHappyPath() throws Exception {
        UUID id = UUID.randomUUID();
        var operation = mock(ApiOperation.class);
        when(operations.findById(id)).thenReturn(Optional.of(operation));
        when(operation.getMethod()).thenReturn("POST");
        when(operation.getPath()).thenReturn("/users");
        when(operation.getRequestSchema()).thenReturn(JSON.readTree("{\"type\":\"integer\",\"minimum\":2,\"maximum\":1}"));

        assertThatThrownBy(() -> new TestGeneratorService(operations, cases).generateValid(id, null, 0))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("satisfies the request schema");
        verifyNoInteractions(cases);
    }

    @Test
    void generatesBoundariesAndEachNegativeCaseWithTheExpectedStatus() throws Exception {
        UUID id = UUID.randomUUID();
        var operation = mock(ApiOperation.class);
        when(operations.findById(id)).thenReturn(Optional.of(operation));
        when(operation.getMethod()).thenReturn("POST");
        when(operation.getPath()).thenReturn("/users");
        when(operation.getRequestSchema()).thenReturn(JSON.readTree("""
                {"type":"object","required":["age","role","username"],"properties":{
                  "age":{"type":"integer","minimum":18,"maximum":65},
                  "role":{"type":"string","enum":["MEMBER"]},
                  "username":{"type":"string","minLength":1,"maxLength":6}
                }}
                """));
        when(operation.getResponsesSchema()).thenReturn(JSON.readTree("{\"201\":null,\"400\":null,\"403\":null}"));
        when(operation.getSecurity()).thenReturn(JSON.readTree("[{\"apiKey\":{\"type\":\"apiKey\",\"in\":\"query\",\"name\":\"key\"}}]"));
        when(cases.saveAll(any())).thenAnswer(call -> call.getArgument(0));

        var result = new TestGeneratorService(operations, cases).generateCases(id, null, 5);

        assertThat(result).extracting(TestCaseDto::testType).contains(TestType.values());
        assertThat(result).extracting(TestCaseDto::orderIndex)
                .containsExactlyElementsOf(IntStream.range(5, 5 + result.size()).boxed().toList());
        for (int boundary : new int[]{17, 18, 65, 66}) {
            assertThat(result).anySatisfy(test -> {
                assertThat(test.testType()).isEqualTo(TestType.BOUNDARY);
                assertThat(test.request().at("/body/age").asInt()).isEqualTo(boundary);
                assertThat(test.assertions().at("/0/expected").asInt())
                        .isEqualTo(boundary < 18 || boundary > 65 ? 400 : 201);
            });
        }
        assertThat(result).anySatisfy(test -> {
            assertThat(test.testType()).isEqualTo(TestType.BOUNDARY);
            assertThat(test.request().at("/body/username").asText()).hasSize(7);
            assertThat(test.assertions().at("/0/expected").asInt()).isEqualTo(400);
        });
        assertThat(result).anySatisfy(test -> {
            assertThat(test.testType()).isEqualTo(TestType.MISSING_REQUIRED);
            assertThat(test.request().at("/body/age").isMissingNode()).isTrue();
        });
        assertThat(result).anySatisfy(test -> {
            assertThat(test.testType()).isEqualTo(TestType.TYPE_ERROR);
            assertThat(test.request().at("/body/age").isTextual()).isTrue();
        });
        assertThat(result.getFirst().request().at("/queryParams/key").asText()).isEqualTo("{{apiKey}}");
        assertThat(result.getLast().testType()).isEqualTo(TestType.AUTH);
        assertThat(result.getLast().request().at("/queryParams/key").isMissingNode()).isTrue();
        assertThat(result.getLast().assertions().at("/0/expected").asInt()).isEqualTo(403);
    }

    @Test
    void generatesCasesFromPathQueryAndHeaderSchemasWithoutARequestBody() {
        var specs = mock(ApiSpecRepository.class);
        when(specs.save(any(ApiSpec.class))).thenAnswer(call -> call.getArgument(0));
        when(operations.saveAll(any())).thenAnswer(call -> call.getArgument(0));
        var imported = new OpenApiImportService(new OpenApiParserService(), specs, operations)
                .importSpec(UUID.randomUUID(), "inventory.yaml", """
                        openapi: 3.0.3
                        info: {title: Inventory, version: '1'}
                        paths:
                          /inventory/{zone}:
                            get:
                              parameters:
                                - {name: zone, in: path, required: true, schema: {type: integer, minimum: 2}}
                                - {name: batchSize, in: query, required: true, schema: {type: integer, minimum: 4, maximum: 7}}
                                - {name: X-Region, in: header, required: true, schema: {type: string, enum: [north, south]}}
                                - {name: label, in: query, schema: {type: string}}
                              responses:
                                '200': {description: OK}
                                '422': {description: Invalid parameter}
                        """);
        UUID operationId = UUID.randomUUID();
        when(operations.findById(operationId)).thenReturn(Optional.of(imported.operations().getFirst()));
        when(cases.saveAll(any())).thenAnswer(call -> call.getArgument(0));

        var generated = new TestGeneratorService(operations, cases).generateCases(operationId, null, 0);
        var happyPath = generated.getFirst();

        assertThat(happyPath.request().at("/queryParams/batchSize").asInt()).isEqualTo(4);
        assertThat(happyPath.request().at("/headers/X-Region").asText()).isEqualTo("north");
        assertThat(generated).allSatisfy(test -> {
            assertThat(test.request().has("body")).isFalse();
            assertThat(test.request().at("/pathParams/zone").isTextual()).isTrue();
            assertThat(test.request().at("/queryParams/label").isMissingNode()).isTrue();
        });
        for (int boundary : new int[]{3, 4, 7, 8}) {
            assertThat(generated).anySatisfy(test -> {
                assertThat(test.testType()).isEqualTo(TestType.BOUNDARY);
                assertThat(test.request().at("/queryParams/batchSize").asInt()).isEqualTo(boundary);
                assertThat(test.request().at("/pathParams/zone").asText()).isEqualTo("2");
                assertThat(test.assertions().at("/0/expected").asInt())
                        .isEqualTo(boundary < 4 || boundary > 7 ? 422 : 200);
            });
        }
        assertThat(generated.stream().filter(test -> test.testType() == TestType.MISSING_REQUIRED).toList())
                .hasSize(2).anySatisfy(test -> assertThat(test.request().at("/headers/X-Region").isMissingNode()).isTrue())
                .anySatisfy(test -> assertThat(test.request().at("/queryParams/batchSize").isMissingNode()).isTrue());
        assertThat(generated).anySatisfy(test -> {
            assertThat(test.testType()).isEqualTo(TestType.TYPE_ERROR);
            assertThat(test.request().at("/pathParams/zone").asText()).isEqualTo("wrong-type");
        });
        assertThat(generated).anySatisfy(test -> {
            assertThat(test.testType()).isEqualTo(TestType.NEGATIVE);
            assertThat(test.request().at("/headers/X-Region").asText()).isNotIn("north", "south");
        });
    }

    @Test
    void generatesTheWirePayloadFromAnImportedOpenApiDocument() {
        var specs = mock(ApiSpecRepository.class);
        when(specs.save(any(ApiSpec.class))).thenAnswer(call -> call.getArgument(0));
        when(operations.saveAll(any())).thenAnswer(call -> call.getArgument(0));
        var imported = new OpenApiImportService(new OpenApiParserService(), specs, operations)
                .importSpec(UUID.randomUUID(), "users.yaml", """
                        openapi: 3.1.0
                        info: {title: Users, version: '1'}
                        paths:
                          /users:
                            post:
                              operationId: createUser
                              requestBody:
                                content:
                                  application/vnd.users+json:
                                    schema: {$ref: '#/components/schemas/User'}
                              responses:
                                '201': {description: Created}
                        components:
                          schemas:
                            User:
                              type: object
                              required: [role]
                              properties:
                                role: {type: string, const: MEMBER}
                        """);
        UUID operationId = UUID.randomUUID();
        when(operations.findById(operationId)).thenReturn(Optional.of(imported.operations().getFirst()));
        when(cases.save(any(TestCaseEntity.class))).thenAnswer(call -> call.getArgument(0));
        var dto = new TestGeneratorService(operations, cases).generateValid(operationId, null, 0);
        var json = JSON.valueToTree(dto);

        assertThat(json.path("operationId").asText()).isEqualTo("createUser");
        assertThat(json.path("testType").asText()).isEqualTo("VALID");
        assertThat(json.at("/request/headers/Content-Type").asText()).isEqualTo("application/vnd.users+json");
        assertThat(json.at("/request/body/role").asText()).isEqualTo("MEMBER");
        assertThat(json.at("/assertions/0/expected").asInt()).isEqualTo(201);
        assertThat(json.path("extractions").isArray()).isTrue();
    }
}
