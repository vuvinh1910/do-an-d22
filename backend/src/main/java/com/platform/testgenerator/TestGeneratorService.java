package com.platform.testgenerator;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.platform.openapi.ApiOperation;
import com.platform.openapi.ApiOperationRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

@Service
public class TestGeneratorService {
    private static final JsonNodeFactory NODES = JsonNodeFactory.instance;
    private final ApiOperationRepository operations;
    private final TestCaseRepository cases;

    public TestGeneratorService(ApiOperationRepository operations, TestCaseRepository cases) {
        this.operations = operations;
        this.cases = cases;
    }

    @Transactional
    public TestCaseDto generateValid(UUID operationId, UUID suiteId, int orderIndex) {
        ApiOperation operation = findOperation(operationId);
        JsonNode bodySchema = requestSchema(operation);
        ObjectNode request = requestFor(operation, bodySchema, true);
        return cases.save(createCase(operation, suiteId, orderIndex, TestType.VALID, "Valid request", request,
                successAssertions(operation))).toDto();
    }

    @Transactional
    public List<TestCaseDto> generateCases(UUID operationId, UUID suiteId, int firstOrderIndex) {
        ApiOperation operation = findOperation(operationId);
        JsonNode bodySchema = requestSchema(operation);
        ObjectNode request = requestFor(operation, bodySchema, true);
        ArrayNode success = successAssertions(operation);
        int order = firstOrderIndex;
        List<TestCaseEntity> generated = new ArrayList<>();
        generated.add(createCase(operation, suiteId, order, TestType.VALID, "Valid request", request, success));
        if (bodySchema != null) {
            int invalidStatus = expectedError(operation, 400, 422);
            for (var variant : RequestBodyVariants.generate(bodySchema, request.get("body"))) {
                ObjectNode mutated = request.deepCopy().set("body", variant.body());
                ArrayNode assertions = variant.valid() ? success : statusAssertion(invalidStatus);
                order = Math.incrementExact(order);
                generated.add(createCase(operation, suiteId, order, variant.type(), variant.description(),
                        mutated, assertions));
            }
        }
        if (requiresAuthentication(operation.getSecurity())) {
            int authStatus = expectedError(operation, 401, 403);
            generated.add(createCase(operation, suiteId, Math.incrementExact(order), TestType.AUTH,
                    "Missing credentials", requestFor(operation, bodySchema, false), statusAssertion(authStatus)));
        }
        return cases.saveAll(generated).stream().map(TestCaseEntity::toDto).toList();
    }

    private ApiOperation findOperation(UUID operationId) {
        Objects.requireNonNull(operationId, "operationId");
        return operations.findById(operationId)
                .orElseThrow(() -> new IllegalArgumentException("Unknown API operation: " + operationId));
    }

    private TestCaseEntity createCase(ApiOperation operation, UUID suiteId, int orderIndex, TestType type,
                                      String description, ObjectNode request, ArrayNode assertions) {
        String name = operation.getMethod() + " " + operation.getPath() + " - " + description;
        return new TestCaseEntity(operation, suiteId, name, type, orderIndex, request, assertions, NODES.arrayNode());
    }

    private ArrayNode successAssertions(ApiOperation operation) {
        int status = successStatus(operation);
        ArrayNode assertions = statusAssertion(status);
        JsonNode responses = operation.getResponsesSchema();
        if (responses != null) {
            JsonNode schema = responses.path(Integer.toString(status));
            if (schema.isMissingNode()) {
                schema = responses.path("2XX");
            }
            if (schema.isMissingNode()) {
                schema = responses.path("default");
            }
            if (schema.isObject() || schema.isBoolean()) {
                assertions.addObject().put("id", "schema").put("type", "JSON_SCHEMA")
                        .set("expectedSchema", Draft7Schema.convert(schema, false));
            }
        }
        return assertions;
    }

    private JsonNode requestSchema(ApiOperation operation) {
        JsonNode schema = operation.getRequestSchema();
        if ((schema == null || schema.isNull()) && operation.getRequestMediaType() != null) {
            throw new IllegalArgumentException("Cannot generate the required request body without a JSON schema");
        }
        return schema == null || schema.isNull() ? null : Draft7Schema.convert(schema, true);
    }

    private ObjectNode requestFor(ApiOperation operation, JsonNode bodySchema, boolean includeCredentials) {
        ObjectNode request = NODES.objectNode().put("method", operation.getMethod()).put("path", operation.getPath());
        ObjectNode headers = request.putObject("headers");
        ObjectNode pathParams = request.putObject("pathParams");
        ObjectNode queryParams = request.putObject("queryParams");
        List<String> cookies = new ArrayList<>();
        if (operation.getParameters() != null) {
            for (JsonNode parameter : operation.getParameters()) {
                String location = parameter.path("in").asText();
                if (!parameter.path("required").asBoolean() && !location.equals("path")) {
                    continue;
                }
                JsonNode schema = parameter.get("schema");
                if (schema == null) {
                    throw new IllegalArgumentException("Required parameter is missing a schema: " + parameter.path("name").asText());
                }
                JsonNode value = SchemaExamples.generate(Draft7Schema.convert(schema, true));
                String name = parameter.path("name").asText();
                switch (location) {
                    case "path" -> pathParams.put(name, scalarParameter(name, value));
                    case "header" -> headers.put(name, scalarParameter(name, value));
                    case "query" -> queryParams.set(name, queryParameter(name, value));
                    case "cookie" -> cookies.add(name + "=" + scalarParameter(name, value));
                    default -> throw new IllegalArgumentException("Unsupported parameter location: " + location);
                }
            }
        }
        if (bodySchema != null) {
            headers.put("Content-Type", Objects.requireNonNullElse(operation.getRequestMediaType(), "application/json"));
            request.set("body", SchemaExamples.generate(bodySchema));
        }
        if (includeCredentials) {
            applySecurity(operation.getSecurity(), headers, queryParams, cookies);
        }
        if (!cookies.isEmpty()) {
            headers.put("Cookie", String.join("; ", cookies));
        }
        return request;
    }

    private void applySecurity(JsonNode alternatives, ObjectNode headers, ObjectNode query, List<String> cookies) {
        if (!requiresAuthentication(alternatives)) {
            return;
        }
        for (JsonNode alternative : alternatives) {
            ObjectNode authHeaders = NODES.objectNode();
            ObjectNode authQuery = NODES.objectNode();
            List<String> authCookies = new ArrayList<>();
            boolean supported = true;
            var schemes = alternative.fields();
            while (schemes.hasNext() && supported) {
                var scheme = schemes.next();
                supported = applyScheme(scheme.getKey(), scheme.getValue(), authHeaders, authQuery, authCookies);
            }
            if (supported) {
                headers.setAll(authHeaders);
                query.setAll(authQuery);
                cookies.addAll(authCookies);
                return;
            }
        }
        throw new IllegalArgumentException("No declared security alternative fits the worker request contract");
    }

    private boolean requiresAuthentication(JsonNode alternatives) {
        if (alternatives == null || alternatives.isEmpty()) {
            return false;
        }
        for (JsonNode alternative : alternatives) {
            if (alternative.isEmpty()) {
                return false;
            }
        }
        return true;
    }

    private boolean applyScheme(String schemeName, JsonNode scheme, ObjectNode headers, ObjectNode query,
                                List<String> cookies) {
        String type = scheme.path("type").asText();
        if (type.equals("apiKey")) {
            String variable = "{{" + schemeName.replaceAll("[^A-Za-z0-9_.-]", "_") + "}}";
            String name = scheme.path("name").asText();
            switch (scheme.path("in").asText()) {
                case "header" -> headers.put(name, variable);
                case "query" -> query.put(name, variable);
                case "cookie" -> cookies.add(name + "=" + variable);
                default -> { return false; }
            }
            return true;
        }
        String schemeType = scheme.path("scheme").asText();
        if (type.equals("oauth2") || type.equals("openIdConnect")
                || type.equals("http") && schemeType.equalsIgnoreCase("bearer")) {
            headers.put("Authorization", "Bearer {{auth_token}}");
            return true;
        }
        if (type.equals("http") && schemeType.equalsIgnoreCase("basic")) {
            headers.put("Authorization", "Basic {{basic_credentials}}");
            return true;
        }
        return false;
    }

    private String scalarParameter(String name, JsonNode value) {
        if (value.isContainerNode() || value.isNull()) {
            throw new IllegalArgumentException("Worker expects a scalar for parameter: " + name);
        }
        return value.asText();
    }

    private JsonNode queryParameter(String name, JsonNode value) {
        if (value.isArray()) {
            value.forEach(item -> scalarParameter(name, item));
        } else {
            scalarParameter(name, value);
        }
        return value;
    }

    private int successStatus(ApiOperation operation) {
        JsonNode responses = operation.getResponsesSchema();
        int fallback = operation.getMethod().equals("POST") ? 201 : 200;
        if (responses == null) {
            return fallback;
        }
        int selected = 300;
        var statuses = responses.fieldNames();
        while (statuses.hasNext()) {
            String status = statuses.next();
            if (status.matches("2[0-9]{2}")) {
                selected = Math.min(selected, Integer.parseInt(status));
            }
        }
        return selected == 300 ? fallback : selected;
    }

    private ArrayNode statusAssertion(int status) {
        ArrayNode assertions = NODES.arrayNode();
        assertions.addObject().put("id", "status").put("type", "STATUS_CODE").put("expected", status);
        return assertions;
    }

    private int expectedError(ApiOperation operation, int primary, int alternative) {
        JsonNode responses = operation.getResponsesSchema();
        return responses != null && !responses.has(Integer.toString(primary))
                && responses.has(Integer.toString(alternative)) ? alternative : primary;
    }
}
