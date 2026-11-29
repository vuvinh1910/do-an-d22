package com.platform.testgenerator;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.networknt.schema.JsonSchema;
import com.networknt.schema.JsonSchemaFactory;
import com.networknt.schema.SchemaValidatorsConfig;
import com.networknt.schema.SpecVersion;

import java.io.IOException;
import java.util.HashSet;
import java.util.Set;

final class Draft7Schema {
    private static final JsonNodeFactory NODES = JsonNodeFactory.instance;
    private static final Set<String> SCHEMA_FIELDS = Set.of("additionalProperties", "additionalItems", "items",
            "contains", "propertyNames", "not", "if", "then", "else");
    private static final Set<String> SCHEMA_LISTS = Set.of("anyOf", "allOf", "oneOf");
    private static final Set<String> SCHEMA_MAPS = Set.of("properties", "patternProperties", "dependencies");
    private static final Set<String> DRAFT7_VALUES = Set.of("$comment", "title", "description", "default", "examples",
            "readOnly", "writeOnly", "type", "enum", "const", "multipleOf", "maximum", "exclusiveMaximum",
            "minimum", "exclusiveMinimum", "maxLength", "minLength", "pattern", "format", "maxItems", "minItems",
            "uniqueItems", "maxProperties", "minProperties", "required", "contentEncoding", "contentMediaType");
    private static final Set<String> OPENAPI_ANNOTATIONS = Set.of("example", "xml", "externalDocs", "deprecated",
            "discriminator", "nullable", "definitions", "$defs");
    private static final JsonSchemaFactory FACTORY = JsonSchemaFactory.getInstance(SpecVersion.VersionFlag.V7,
            builder -> builder.enableSchemaCache(false).schemaLoaders(loaders -> loaders.add(iri -> {
                throw new IllegalArgumentException("External JSON Schema sources are unsupported");
            })));
    private static final JsonSchema META_SCHEMA = loadMetaSchema();

    private final JsonNode root;
    private final String excludedProperty;
    private int convertedNodes;

    private Draft7Schema(JsonNode root, boolean request) {
        this.root = root;
        this.excludedProperty = request ? "readOnly" : "writeOnly";
    }

    static JsonNode convert(JsonNode source, boolean request) {
        JsonNode converted = new Draft7Schema(source, request).convert(source, new HashSet<>(), 0);
        if (!META_SCHEMA.validate(converted).isEmpty()) {
            throw new IllegalArgumentException("OpenAPI schema could not be converted to a valid Draft 7 schema");
        }
        return converted;
    }

    static JsonSchema validator(JsonNode schema) {
        var config = new SchemaValidatorsConfig();
        config.setFormatAssertionsEnabled(true);
        config.setHandleNullableField(false);
        return FACTORY.getSchema(schema, config);
    }

    private static JsonSchema loadMetaSchema() {
        try (var stream = JsonSchemaFactory.class.getResourceAsStream("/draft-07/schema")) {
            if (stream == null) {
                throw new IllegalStateException("Draft 7 meta-schema is unavailable");
            }
            return FACTORY.getSchema(new ObjectMapper().readTree(stream));
        } catch (IOException e) {
            throw new IllegalStateException("Draft 7 meta-schema is unavailable", e);
        }
    }

    private JsonNode convert(JsonNode source, Set<String> visiting, int depth) {
        if (depth > 64 || ++convertedNodes > 10000) {
            throw new IllegalArgumentException("Schema exceeds the worker's supported size or depth");
        }
        if (source.isBoolean()) {
            return source;
        }
        if (!source.isObject()) {
            throw new IllegalArgumentException("Expected an OpenAPI schema object or boolean");
        }

        ObjectNode output = NODES.objectNode();
        source.fields().forEachRemaining(entry -> {
            String key = entry.getKey();
            JsonNode value = entry.getValue();
            if (SCHEMA_FIELDS.contains(key) && !(key.equals("items") && value.isArray())) {
                output.set(key, convert(value, visiting, depth + 1));
            } else if (SCHEMA_LISTS.contains(key) || key.equals("items")) {
                ArrayNode list = output.putArray(key);
                value.forEach(child -> list.add(convert(child, visiting, depth + 1)));
            } else if (SCHEMA_MAPS.contains(key)) {
                ObjectNode map = output.putObject(key);
                value.fields().forEachRemaining(child -> map.set(child.getKey(),
                        key.equals("dependencies") && child.getValue().isArray() ? child.getValue().deepCopy()
                                : convert(child.getValue(), visiting, depth + 1)));
            } else if (DRAFT7_VALUES.contains(key)) {
                output.set(key, value.deepCopy());
            } else if (!OPENAPI_ANNOTATIONS.contains(key) && !key.startsWith("x-") && !key.equals("$ref")) {
                throw new IllegalArgumentException("Unsupported JSON Schema keyword: " + key);
            }
        });

        convertExclusiveBound(output, "minimum", "exclusiveMinimum");
        convertExclusiveBound(output, "maximum", "exclusiveMaximum");
        if (source.has("example") && !output.has("examples")) {
            output.putArray("examples").add(source.get("example").deepCopy());
        }
        if (source.path("nullable").asBoolean(false) && output.path("type").isTextual()
                && !output.path("type").asText().equals("null")) {
            String type = output.get("type").textValue();
            output.putArray("type").add(type).add("null");
        }
        omitRequiredAccessRestrictedProperties(output);
        if (!source.has("$ref")) {
            return output;
        }

        String reference = source.path("$ref").asText();
        if (!reference.startsWith("#/") || !visiting.add(reference)) {
            throw new IllegalArgumentException("Unsupported or recursive schema reference: " + reference);
        }
        JsonNode target = convert(root.at(reference.substring(1)), visiting, depth + 1);
        visiting.remove(reference);
        if (output.isEmpty()) {
            return target;
        }
        output.withArray("allOf").add(target);
        return output;
    }

    private void omitRequiredAccessRestrictedProperties(ObjectNode schema) {
        JsonNode properties = schema.path("properties");
        if (schema.get("required") instanceof ArrayNode required) {
            for (int i = required.size() - 1; i >= 0; i--) {
                if (properties.path(required.get(i).asText()).path(excludedProperty).asBoolean(false)) {
                    required.remove(i);
                }
            }
        }
    }

    private static void convertExclusiveBound(ObjectNode schema, String inclusive, String exclusive) {
        if (schema.path(exclusive).isBoolean()) {
            if (schema.remove(exclusive).asBoolean() && schema.has(inclusive)) {
                schema.set(exclusive, schema.remove(inclusive));
            }
        }
    }
}
