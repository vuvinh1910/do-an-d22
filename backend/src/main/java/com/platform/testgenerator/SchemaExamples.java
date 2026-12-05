package com.platform.testgenerator;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.networknt.schema.JsonSchema;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;

final class SchemaExamples {
    private static final JsonNodeFactory NODES = JsonNodeFactory.instance;
    static final int MAX_SAMPLE_LENGTH = 10000;

    private SchemaExamples() {
    }

    static JsonNode generate(JsonNode schema) {
        return select(schema, 0);
    }

    private static JsonNode select(JsonNode schema, int seed) {
        JsonSchema validator = Draft7Schema.validator(schema);
        for (String property : List.of("const", "default")) {
            JsonNode sample = schema.get(property);
            if (sample != null && validator.validate(sample).isEmpty()) {
                return sample.deepCopy();
            }
        }
        for (String property : List.of("enum", "examples")) {
            JsonNode choices = schema.path(property);
            for (int i = 0; i < choices.size(); i++) {
                JsonNode sample = choices.get((i + seed) % choices.size());
                if (validator.validate(sample).isEmpty()) {
                    return sample.deepCopy();
                }
            }
        }

        for (String combination : List.of("oneOf", "anyOf", "allOf")) {
            for (JsonNode branch : schema.path(combination)) {
                try {
                    JsonNode sample = select(branch, seed);
                    if (validator.validate(sample).isEmpty()) {
                        return sample;
                    }
                } catch (NoSampleException ignored) {
                    // A later branch may satisfy the complete schema.
                }
            }
        }

        for (String type : types(schema)) {
            try {
                JsonNode sample = build(schema, type, seed);
                if (validator.validate(sample).isEmpty()) {
                    return sample;
                }
                if (type.equals("string") && schema.path("pattern").isTextual()) {
                    JsonNode matching = PatternExamples.find(schema, validator, seed);
                    if (matching != null) {
                        return matching;
                    }
                }
            } catch (NoSampleException ignored) {
                // A type union can have another satisfiable member.
            }
        }
        throw new NoSampleException("Cannot generate a sample that satisfies the request schema");
    }

    private static List<String> types(JsonNode schema) {
        JsonNode type = schema.path("type");
        if (type.isArray()) {
            List<String> types = new ArrayList<>();
            type.forEach(item -> types.add(item.asText()));
            return types;
        }
        if (type.isTextual()) {
            return List.of(type.textValue());
        }
        if (schema.has("properties") || schema.has("required") || schema.has("allOf")) {
            return List.of("object");
        }
        if (schema.has("items")) {
            return List.of("array");
        }
        return List.of("string");
    }

    private static JsonNode build(JsonNode schema, String type, int seed) {
        return switch (type) {
            case "object" -> object(schema, seed);
            case "array" -> array(schema, seed);
            case "integer", "number" -> number(schema, type.equals("integer"), seed);
            case "boolean" -> NODES.booleanNode(seed % 2 == 0);
            case "null" -> NODES.nullNode();
            case "string" -> string(schema, seed);
            default -> throw new NoSampleException("Unsupported sample type: " + type);
        };
    }

    private static ObjectNode object(JsonNode schema, int seed) {
        ObjectNode value = NODES.objectNode();
        for (JsonNode branch : schema.path("allOf")) {
            if (select(branch, seed) instanceof ObjectNode properties) {
                value.setAll(properties);
            }
        }
        schema.path("properties").fields().forEachRemaining(entry -> {
            if (!entry.getValue().path("readOnly").asBoolean()) {
                try {
                    value.set(entry.getKey(), select(entry.getValue(), seed));
                } catch (NoSampleException ignored) {
                    // Final validation still requires every mandatory field.
                }
            }
        });
        return value;
    }

    private static JsonNode array(JsonNode schema, int seed) {
        int maximum = schema.path("maxItems").asInt(1);
        int length = schema.path("minItems").asInt(Math.min(1, maximum));
        if (length > MAX_SAMPLE_LENGTH) {
            throw new NoSampleException("Array sample exceeds the supported length");
        }
        var value = NODES.arrayNode();
        JsonNode items = schema.path("items");
        for (int i = 0; i < length; i++) {
            JsonNode item = items.isArray() ? items.path(i) : items;
            value.add(select(item.isMissingNode() ? NODES.booleanNode(true) : item, seed + i));
        }
        return value;
    }

    private static JsonNode number(JsonNode schema, boolean integer, int seed) {
        BigDecimal multiple = schema.has("multipleOf") ? schema.get("multipleOf").decimalValue() : null;
        if (integer && multiple != null) {
            BigDecimal reduced = multiple.stripTrailingZeros();
            if (reduced.scale() > 10000) {
                throw new NoSampleException("Numeric sample exceeds the supported precision");
            }
            BigInteger numerator = reduced.unscaledValue().abs();
            multiple = reduced.scale() <= 0 ? reduced : new BigDecimal(numerator.divide(
                    numerator.gcd(BigInteger.TEN.pow(reduced.scale()))));
        }
        BigDecimal step = multiple == null ? BigDecimal.ONE : multiple;
        BigDecimal lower = schema.has("minimum") ? schema.get("minimum").decimalValue() : null;
        BigDecimal upper = schema.has("maximum") ? schema.get("maximum").decimalValue() : null;
        JsonNode exclusiveLower = schema.path("exclusiveMinimum");
        JsonNode exclusiveUpper = schema.path("exclusiveMaximum");
        if (exclusiveLower.isNumber() && (lower == null || exclusiveLower.decimalValue().compareTo(lower) >= 0)) {
            lower = exclusiveLower.decimalValue();
            if (!integer && multiple == null) {
                step = BigDecimal.ONE.scaleByPowerOfTen(-Math.max(lower.scale(),
                        upper == null ? 0 : upper.scale()) - 1);
            }
            lower = integer || multiple != null
                    ? lower.divide(step, 0, RoundingMode.FLOOR).add(BigDecimal.ONE).multiply(step)
                    : lower.add(step);
        }
        if (exclusiveUpper.isNumber() && (upper == null || exclusiveUpper.decimalValue().compareTo(upper) <= 0)) {
            upper = exclusiveUpper.decimalValue();
            if (!integer && multiple == null) {
                step = BigDecimal.ONE.scaleByPowerOfTen(-Math.max(upper.scale(),
                        lower == null ? 0 : lower.scale()) - 1);
            }
            upper = integer || multiple != null
                    ? upper.divide(step, 0, RoundingMode.CEILING).subtract(BigDecimal.ONE).multiply(step)
                    : upper.subtract(step);
        }
        BigDecimal value = BigDecimal.valueOf(seed);
        if (lower != null && lower.compareTo(value) > 0) {
            value = lower;
        }
        if (upper != null && upper.compareTo(value) < 0) {
            value = upper;
        }
        if (integer || multiple != null) {
            value = value.divide(step, 0, RoundingMode.CEILING).multiply(step);
            if (upper != null && value.compareTo(upper) > 0) {
                value = upper.divide(step, 0, RoundingMode.FLOOR).multiply(step);
            }
        }
        return integer ? NODES.numberNode(value.toBigIntegerExact()) : NODES.numberNode(value);
    }

    private static JsonNode string(JsonNode schema, int seed) {
        String example = switch (schema.path("format").asText()) {
            case "email", "idn-email" -> "tester" + seed + "@example.com";
            case "uuid" -> "550e8400-e29b-41d4-a716-446655440000";
            case "date" -> "2025-01-01";
            case "date-time" -> "2025-01-01T12:00:00Z";
            case "time" -> "12:00:00Z";
            case "hostname" -> "example.com";
            case "ipv4" -> "192.0.2.1";
            case "ipv6" -> "2001:db8::1";
            case "uri", "url", "uri-reference" -> "https://example.com";
            default -> seed == 0 ? "sample" : "sample" + seed;
        };
        int min = schema.path("minLength").asInt(0);
        int max = schema.path("maxLength").asInt(MAX_SAMPLE_LENGTH);
        if (min > MAX_SAMPLE_LENGTH) {
            throw new NoSampleException("String sample exceeds the supported length");
        }
        return NODES.textNode(example.substring(0, Math.min(example.length(), max))
                + "a".repeat(Math.max(0, min - example.length())));
    }

    private static final class NoSampleException extends IllegalArgumentException {
        private NoSampleException(String message) {
            super(message);
        }
    }
}
