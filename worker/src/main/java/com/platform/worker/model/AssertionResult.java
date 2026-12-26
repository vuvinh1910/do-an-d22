package com.platform.worker.model;

import com.fasterxml.jackson.databind.JsonNode;

/**
 * DTO lưu kết quả chấm điểm của từng quy tắc Assertion riêng lẻ (đạt/lỗi, giá trị kỳ vọng, giá trị thực tế, thông báo),
 * khớp với hợp đồng kết quả trong docs/api-contract/result-contract.md.
 */
public record AssertionResult(String ruleId, String type, boolean passed, JsonNode expected,
                              JsonNode actual, String message) {
    public AssertionResult {
        expected = ModelSnapshots.json(expected);
        actual = ModelSnapshots.json(actual);
    }

    @Override
    public JsonNode expected() {
        return ModelSnapshots.json(expected);
    }

    @Override
    public JsonNode actual() {
        return ModelSnapshots.json(actual);
    }
}