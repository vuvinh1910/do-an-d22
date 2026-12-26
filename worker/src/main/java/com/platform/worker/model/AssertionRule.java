package com.platform.worker.model;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.databind.JsonNode;

/**
 * DTO mô tả một quy tắc kiểm tra phản hồi (Assertion) gắn với Test Case theo hợp đồng testcase-contract.md:
 * gồm loại kiểm tra (STATUS_CODE, HEADER, RESPONSE_TIME, JSON_PATH, JSON_SCHEMA), toán tử và giá trị/lược đồ kỳ vọng.
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record AssertionRule(String id, String type, JsonNode expected, String operator,
                            String jsonPath, JsonNode expectedSchema, String description, String headerName) {
    public AssertionRule {
        if (headerName != null && !"HEADER".equals(type)) {
            throw new IllegalArgumentException("headerName is only supported for HEADER rules");
        }
        expected = ModelSnapshots.json(expected);
        expectedSchema = ModelSnapshots.json(expectedSchema);
    }

    /** Preserve source compatibility for existing non-header rule construction. */
    public AssertionRule(String id, String type, JsonNode expected, String operator,
                         String jsonPath, JsonNode expectedSchema, String description) {
        this(id, type, expected, operator, jsonPath, expectedSchema, description, null);
    }

    @Override
    public JsonNode expected() {
        return ModelSnapshots.json(expected);
    }

    @Override
    public JsonNode expectedSchema() {
        return ModelSnapshots.json(expectedSchema);
    }
}