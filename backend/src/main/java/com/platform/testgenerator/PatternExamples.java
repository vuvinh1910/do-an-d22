package com.platform.testgenerator;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.TextNode;
import com.github.curiousoddman.rgxgen.RgxGen;
import com.github.curiousoddman.rgxgen.nodes.GroupRef;
import com.github.curiousoddman.rgxgen.nodes.NotSymbol;
import com.github.curiousoddman.rgxgen.nodes.Repeat;
import com.github.curiousoddman.rgxgen.visitors.GenerationVisitor;
import com.networknt.schema.JsonSchema;

import java.util.HashMap;
import java.util.Random;

final class PatternExamples {
    private static final int MAX_ATTEMPTS = 32;
    private static final int MAX_PATTERN_LENGTH = 1024;

    private PatternExamples() {
    }

    static JsonNode find(JsonNode schema, JsonSchema validator, int seed) {
        String pattern = schema.path("pattern").textValue();
        if (pattern.length() > MAX_PATTERN_LENGTH) {
            return null;
        }
        int maxLength = Math.min(schema.path("maxLength").asInt(SchemaExamples.MAX_SAMPLE_LENGTH),
                SchemaExamples.MAX_SAMPLE_LENGTH);
        int minLength = schema.path("minLength").asInt(0);
        RgxGen generator;
        try {
            generator = RgxGen.parse(pattern);
        } catch (RuntimeException e) {
            // Some JSON Schema expressions cannot be used to synthesize a value with this library.
            return null;
        }
        Random random = new Random(seed);
        int repeatLimit = Math.min(maxLength, Math.max(100, minLength));
        for (int attempt = 0; attempt < MAX_ATTEMPTS; attempt++) {
            var visitor = new BoundedGeneration(random, repeatLimit);
            try {
                generator.visit(visitor);
            } catch (IllegalArgumentException e) {
                continue;
            }
            String value = visitor.getString();
            int length = value.codePointCount(0, value.length());
            if (length >= minLength && length <= maxLength) {
                var candidate = TextNode.valueOf(value);
                if (validator.validate(candidate).isEmpty()) {
                    return candidate;
                }
            }
        }
        return null;
    }

    private static final class BoundedGeneration extends GenerationVisitor {
        private final int repeatLimit;
        private int remainingRepetitions = SchemaExamples.MAX_SAMPLE_LENGTH;

        private BoundedGeneration(Random random, int repeatLimit) {
            super(random, new HashMap<>(), null);
            this.repeatLimit = repeatLimit;
        }

        @Override
        public void visit(Repeat repeat) {
            int min = repeat.getMin();
            int max = repeat.getMax() < 0 ? Math.max(min, repeatLimit) : Math.min(repeat.getMax(), Math.max(min, repeatLimit));
            max = Math.min(max, remainingRepetitions);
            if (max < min) {
                throw new IllegalArgumentException("Pattern repetition exceeds the sample budget");
            }
            int count = aRandom.nextInt(min, max + 1);
            remainingRepetitions -= count;
            for (int i = 0; i < count; i++) {
                repeat.getNode().visit(this);
                checkLength();
            }
        }

        @Override
        public void visit(GroupRef reference) {
            super.visit(reference);
            checkLength();
        }

        @Override
        public void visit(NotSymbol symbol) {
            throw new IllegalArgumentException("Unsupported pattern construct for sample generation");
        }

        private void checkLength() {
            if (aStringBuilder.length() > SchemaExamples.MAX_SAMPLE_LENGTH * 2) {
                throw new IllegalArgumentException("Pattern sample exceeds the supported length");
            }
        }
    }
}
