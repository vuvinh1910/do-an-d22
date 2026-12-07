package com.platform.openapi;

import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.fasterxml.jackson.dataformat.yaml.YAMLFactory;
import io.swagger.v3.oas.models.PathItem;
import io.swagger.v3.parser.OpenAPIV3Parser;
import io.swagger.v3.parser.core.models.ParseOptions;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

@Service
public class OpenApiParserService {
    private static final ObjectMapper JSON = configure(new ObjectMapper());
    private static final ObjectMapper YAML = configure(new ObjectMapper(new YAMLFactory()));
    private static final JsonNodeFactory NODES = JsonNodeFactory.instance;

    public ParsedSpec parse(String rawContent, SpecFormat format) {
        if (rawContent == null || rawContent.isBlank() || format == null) {
            throw new InvalidOpenApiException("OpenAPI content and format are required");
        }
        JsonNode document = readDocument(rawContent, format);
        if (!document.path("openapi").asText().matches("3\\.[01]\\.[0-9]+")) {
            throw new InvalidOpenApiException("Only OpenAPI 3.0 and 3.1 documents are supported");
        }
        ParseOptions options = new ParseOptions();
        options.setResolve(false);
        var result = new OpenAPIV3Parser().readContents(document.toString(), null, options);
        if (result.getOpenAPI() == null || (result.getMessages() != null && !result.getMessages().isEmpty())) {
            throw new InvalidOpenApiException("Invalid OpenAPI document: " + result.getMessages());
        }
        var api = result.getOpenAPI();
        return new ParsedSpec(api.getInfo().getTitle(), api.getInfo().getVersion(), readEndpoints(document));
    }

    private static ObjectMapper configure(ObjectMapper mapper) {
        return mapper.enable(JsonParser.Feature.STRICT_DUPLICATE_DETECTION)
                .enable(DeserializationFeature.FAIL_ON_TRAILING_TOKENS)
                .enable(DeserializationFeature.USE_BIG_DECIMAL_FOR_FLOATS);
    }

    private JsonNode readDocument(String rawContent, SpecFormat format) {
        try {
            return (format == SpecFormat.JSON ? JSON : YAML).readTree(rawContent);
        } catch (JsonProcessingException e) {
            throw new InvalidOpenApiException("Invalid OpenAPI " + format + " syntax", e);
        }
    }

    private List<Endpoint> readEndpoints(JsonNode document) {
        // Read the original schema trees to preserve schema keywords and boolean schemas from OpenAPI 3.1.
        LocalOpenApiReferences references = new LocalOpenApiReferences(document);
        List<Endpoint> endpoints = new ArrayList<>();
        document.path("paths").fields().forEachRemaining(entry -> {
            String path = entry.getKey();
            if (path.startsWith("/")) {
                JsonNode pathItem = references.resolveObject(entry.getValue());
                for (PathItem.HttpMethod method : PathItem.HttpMethod.values()) {
                    JsonNode operation = pathItem.get(method.name().toLowerCase(Locale.ROOT));
                    if (operation != null) {
                        endpoints.add(readEndpoint(document, references, path, pathItem, method, operation));
                    }
                }
            }
        });
        return List.copyOf(endpoints);
    }

    private Endpoint readEndpoint(JsonNode document, LocalOpenApiReferences references, String path,
                                  JsonNode pathItem, PathItem.HttpMethod method, JsonNode operation) {
        Map<List<String>, JsonNode> parameters = new LinkedHashMap<>();
        mergeParameters(parameters, pathItem.path("parameters"), references);
        mergeParameters(parameters, operation.path("parameters"), references);

        JsonNode request = references.resolveObject(operation.path("requestBody"));
        ObjectNode responses = NODES.objectNode();
        operation.path("responses").fields().forEachRemaining(entry -> {
            if (!entry.getKey().startsWith("x-")) {
                JsonNode response = references.resolveObject(entry.getValue());
                responses.set(entry.getKey(), jsonSchema(response, references));
            }
        });

        ArrayNode parameterList = NODES.arrayNode().addAll(parameters.values());
        JsonNode requirements = operation.has("security") ? operation.get("security") : document.path("security");
        JsonNode schemes = document.path("components").path("securitySchemes");
        var requestMedia = jsonMedia(request);
        String mediaType = requestMedia != null ? requestMedia.getKey()
                : request.path("required").asBoolean(false) ? firstMediaType(request) : null;
        return new Endpoint(method.name(), path, operation.path("operationId").asText(null),
                operation.path("summary").asText(null), parameterList,
                requestMedia == null ? null : references.bundleSchema(requestMedia.getValue().get("schema")),
                mediaType, responses,
                readSecurity(requirements, schemes, references));
    }

    private void mergeParameters(Map<List<String>, JsonNode> parameters, JsonNode entries,
                                 LocalOpenApiReferences references) {
        entries.forEach(entry -> {
            JsonNode resolved = references.resolveObject(entry);
            if (!(resolved instanceof ObjectNode parameter) || !parameter.hasNonNull("name")
                    || !parameter.hasNonNull("in")) {
                throw new InvalidOpenApiException("OpenAPI parameter must have a name and location");
            }
            String name = parameter.get("name").asText();
            String location = parameter.get("in").asText();
            ObjectNode normalized = parameter.deepCopy();
            if (parameter.has("schema")) {
                normalized.set("schema", references.bundleSchema(parameter.get("schema")));
            }
            parameters.put(List.of(location, name), normalized);
        });
    }

    private JsonNode jsonSchema(JsonNode message, LocalOpenApiReferences references) {
        var media = jsonMedia(message);
        return media == null ? null : references.bundleSchema(media.getValue().get("schema"));
    }

    private String firstMediaType(JsonNode message) {
        var mediaTypes = message.path("content").fieldNames();
        return mediaTypes.hasNext() ? mediaTypes.next() : null;
    }

    private Map.Entry<String, JsonNode> jsonMedia(JsonNode message) {
        JsonNode content = message.path("content");
        if (content.path("application/json").has("schema")) {
            return Map.entry("application/json", content.get("application/json"));
        }
        var media = content.fields();
        while (media.hasNext()) {
            var entry = media.next();
            if (entry.getKey().endsWith("+json") && entry.getValue().has("schema")) {
                return entry;
            }
        }
        return null;
    }

    private ArrayNode readSecurity(JsonNode requirements, JsonNode schemes, LocalOpenApiReferences references) {
        ArrayNode security = NODES.arrayNode();
        requirements.forEach(requirement -> {
            ObjectNode alternative = security.addObject();
            requirement.fields().forEachRemaining(entry -> {
                JsonNode scheme = references.resolveObject(schemes.path(entry.getKey()));
                if (!(scheme instanceof ObjectNode definition)) {
                    throw new InvalidOpenApiException("Undefined security scheme: " + entry.getKey());
                }
                ObjectNode details = definition.deepCopy();
                details.set("scopes", entry.getValue());
                alternative.set(entry.getKey(), details);
            });
        });
        return security;
    }

    public record ParsedSpec(String title, String version, List<Endpoint> endpoints) {
    }

    public record Endpoint(String method, String path, String operationId, String summary, JsonNode parameters,
                           JsonNode requestSchema, String requestMediaType, JsonNode responsesSchema, JsonNode security) {
    }
}
