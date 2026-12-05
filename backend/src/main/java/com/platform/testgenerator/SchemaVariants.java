package com.platform.testgenerator;

import com.fasterxml.jackson.core.JsonPointer;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.networknt.schema.JsonSchema;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

final class SchemaVariants {
    private static final JsonNodeFactory NODES = JsonNodeFactory.instance;
    private static final int MAX_STRING_LENGTH = 10000;

    private final JsonNode original;
    private final String rootName;
    private final JsonSchema validator;
    private final List<Variant> variants = new ArrayList<>();
    private final Set<VariantKey> emitted = new HashSet<>();

    private SchemaVariants(JsonNode schema, JsonNode original, String rootName) {
        this.original = original;
        this.rootName = rootName;
        this.validator = Draft7Schema.validator(schema);
    }

    static List<Variant> generate(JsonNode schema, JsonNode value, String rootName) {
        var generator = new SchemaVariants(schema, value, rootName);
        generator.visit(schema, value, JsonPointer.empty());
        return List.copyOf(generator.variants);
    }

    private void visit(JsonNode schema, JsonNode value, JsonPointer path) {
        if (!schema.isObject()) {
            return;
        }
        if (schema.has("type") && !value.isNull()) {
            JsonNode wrongType = value.isTextual() ? NODES.booleanNode(true) : NODES.textNode("wrong-type");
            add(TestType.TYPE_ERROR, path, "wrong type", wrongType, false);
        }
        if (value.isNumber()) {
            numberBounds(schema, path, "minimum", "exclusiveMinimum", BigDecimal.ONE.negate());
            numberBounds(schema, path, "maximum", "exclusiveMaximum", BigDecimal.ONE);
        }
        if (value.isTextual()) {
            add(TestType.BOUNDARY, path, "empty string", NODES.textNode(""), null);
            stringBound(schema, path, "minLength", -1);
            stringBound(schema, path, "maxLength", 1);
        }
        if (schema.has("enum")) {
            add(TestType.NEGATIVE, path, "value outside enum", outsideEnum(value, schema.path("enum")), false);
        }
        if (value.isObject()) {
            for (JsonNode field : schema.path("required")) {
                if (value.has(field.textValue())) {
                    add(TestType.MISSING_REQUIRED, child(path, field.textValue()), "missing required field", null, false);
                }
            }
            schema.path("properties").fields().forEachRemaining(entry -> {
                if (value.has(entry.getKey())) {
                    visit(entry.getValue(), value.get(entry.getKey()), child(path, entry.getKey()));
                }
            });
        }
        if (value.isArray()) {
            JsonNode items = schema.path("items");
            for (int i = 0; i < value.size(); i++) {
                visit(items.isArray() ? items.path(i) : items, value.get(i), child(path, Integer.toString(i)));
            }
        }
        for (String combination : List.of("allOf", "anyOf", "oneOf")) {
            for (JsonNode branch : schema.path(combination)) {
                visit(branch, value, path);
            }
        }
    }

    private void numberBounds(JsonNode schema, JsonPointer path, String inclusive, String exclusive, BigDecimal step) {
        if (schema.path(inclusive).isNumber()) {
            BigDecimal bound = schema.get(inclusive).decimalValue();
            add(TestType.BOUNDARY, path, inclusive, number(bound), null);
            add(TestType.BOUNDARY, path, inclusive + (step.signum() < 0 ? " - 1" : " + 1"),
                    number(bound.add(step)), false);
        }
        if (schema.path(exclusive).isNumber()) {
            BigDecimal bound = schema.get(exclusive).decimalValue();
            add(TestType.BOUNDARY, path, exclusive, number(bound), false);
            add(TestType.BOUNDARY, path, exclusive + " outside", number(bound.add(step)), false);
        }
    }

    private void stringBound(JsonNode schema, JsonPointer path, String keyword, int step) {
        JsonNode limit = schema.path(keyword);
        if (limit.canConvertToInt() && limit.asInt() >= 0 && limit.asInt() < MAX_STRING_LENGTH) {
            add(TestType.BOUNDARY, path, keyword, NODES.textNode("a".repeat(limit.asInt())), null);
            int outside = limit.asInt() + step;
            if (outside >= 0) {
                add(TestType.BOUNDARY, path, keyword + " outside", NODES.textNode("a".repeat(outside)), false);
            }
        }
    }

    private JsonNode outsideEnum(JsonNode value, JsonNode choices) {
        if (value.isTextual()) {
            return NODES.textNode(value.textValue() + "_other".repeat(choices.size() + 1));
        }
        if (value.isNumber()) {
            BigDecimal max = value.decimalValue();
            for (JsonNode choice : choices) {
                if (choice.isNumber()) {
                    max = max.max(choice.decimalValue());
                }
            }
            return number(max.add(BigDecimal.ONE));
        }
        return value.isBoolean() ? NODES.booleanNode(!value.booleanValue()) : value;
    }

    private void add(TestType type, JsonPointer path, String description, JsonNode replacement, Boolean expectedValid) {
        JsonNode updated = path.matches() ? replacement : update(original.deepCopy(), path, replacement);
        boolean valid = validator.validate(updated).isEmpty();
        if ((expectedValid == null || valid == expectedValid) && emitted.add(new VariantKey(type, updated))) {
            variants.add(new Variant(type, (path.matches() ? rootName : path.toString()) + " " + description,
                    updated, valid));
        }
    }

    private JsonNode update(JsonNode copy, JsonPointer path, JsonNode replacement) {
        JsonNode parent = copy.at(path.head());
        JsonPointer field = path.last();
        if (parent instanceof ObjectNode object) {
            if (replacement == null) {
                object.remove(field.getMatchingProperty());
            } else {
                object.set(field.getMatchingProperty(), replacement);
            }
        } else if (parent instanceof ArrayNode array) {
            array.set(field.getMatchingIndex(), replacement);
        }
        return copy;
    }

    private static JsonPointer child(JsonPointer path, String property) {
        return path.appendProperty(property);
    }

    private static JsonNode number(BigDecimal value) {
        return value.stripTrailingZeros().scale() <= 0 ? NODES.numberNode(value.toBigIntegerExact())
                : NODES.numberNode(value);
    }

    record Variant(TestType type, String description, JsonNode value, boolean valid) {
    }

    private record VariantKey(TestType type, JsonNode value) {
    }
}
