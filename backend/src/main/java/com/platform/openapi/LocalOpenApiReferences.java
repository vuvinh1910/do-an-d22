package com.platform.openapi;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import com.fasterxml.jackson.databind.node.ObjectNode;

import java.net.URI;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

final class LocalOpenApiReferences {
    private static final List<String> SCHEMA_FIELDS = List.of("items", "additionalItems", "additionalProperties",
            "unevaluatedItems", "unevaluatedProperties", "not", "contains", "propertyNames", "if", "then", "else",
            "contentSchema");
    private static final List<String> SCHEMA_MAPS = List.of("properties", "patternProperties", "definitions",
            "$defs", "dependentSchemas", "dependencies");
    private static final List<String> SCHEMA_ARRAYS = List.of("allOf", "anyOf", "oneOf", "prefixItems");

    private final JsonNode document;

    LocalOpenApiReferences(JsonNode document) {
        this.document = document;
    }

    JsonNode resolveObject(JsonNode value) {
        Set<String> visited = new HashSet<>();
        while (value.has("$ref")) {
            String pointer = pointer(value.get("$ref"));
            if (!visited.add(pointer)) {
                throw new InvalidOpenApiException("Circular OpenAPI object reference: #" + pointer);
            }
            value = target(pointer);
        }
        return value;
    }

    JsonNode bundleSchema(JsonNode schema) {
        if (schema == null || !schema.isObject()) {
            return schema;
        }
        ObjectNode root = schema.deepCopy();
        SchemaBundle bundle = new SchemaBundle(root.path("definitions"));
        bundle.rewrite(root);
        if (!bundle.definitions.isEmpty()) {
            root.withObjectProperty("definitions").setAll(bundle.definitions);
        }
        return root;
    }

    private String pointer(JsonNode reference) {
        if (reference.isTextual() && reference.textValue().startsWith("#/")) {
            try {
                return URI.create(reference.textValue()).getFragment();
            } catch (IllegalArgumentException e) {
                throw new InvalidOpenApiException("Invalid OpenAPI reference: " + reference.asText(), e);
            }
        }
        throw new InvalidOpenApiException("OpenAPI references must be local JSON Pointers: " + reference.asText());
    }

    private JsonNode target(String pointer) {
        JsonNode target = document.at(pointer);
        if (target.isMissingNode()) {
            throw new InvalidOpenApiException("Unresolved OpenAPI reference: #" + pointer);
        }
        return target;
    }

    private final class SchemaBundle {
        private final JsonNode existingDefinitions;
        private final ObjectNode definitions = JsonNodeFactory.instance.objectNode();
        private final Map<String, String> names = new LinkedHashMap<>();
        private int nextName;

        private SchemaBundle(JsonNode existingDefinitions) {
            this.existingDefinitions = existingDefinitions;
        }

        private void rewrite(JsonNode schema) {
            if (schema instanceof ObjectNode object) {
                if (object.has("$ref")) {
                    String pointer = pointer(object.get("$ref"));
                    String name = names.get(pointer);
                    if (name == null) {
                        do {
                            name = "openapi" + nextName++;
                        } while (existingDefinitions.has(name));
                        names.put(pointer, name);
                        JsonNode target = target(pointer).deepCopy();
                        if (!target.isObject() && !target.isBoolean()) {
                            throw new InvalidOpenApiException("Reference does not point to a schema: #" + pointer);
                        }
                        rewrite(target);
                        definitions.set(name, target);
                    }
                    object.put("$ref", "#/definitions/" + name);
                }
                SCHEMA_FIELDS.forEach(field -> rewrite(object.path(field)));
                SCHEMA_MAPS.forEach(field -> object.path(field).forEach(this::rewrite));
                SCHEMA_ARRAYS.forEach(field -> object.path(field).forEach(this::rewrite));
            } else if (schema.isArray()) {
                schema.forEach(this::rewrite);
            }
        }
    }
}
