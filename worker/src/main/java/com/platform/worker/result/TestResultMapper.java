package com.platform.worker.result;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.platform.worker.model.AssertionResult;
import com.platform.worker.model.TestResult;
import com.platform.worker.runtime.SequentialExecution.StepResult;

import java.net.URI;
import java.time.Clock;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

/**
 * Lớp chuyển đổi và lọc bảo mật giữa kết quả thực thi thô (StepResult) và bản ghi TestResult lưu vào PostgreSQL.
 * Hỗ trợ 2 chế độ che dữ liệu nhạy cảm:
 * - FULL: che sạch toàn bộ URL, Header, Body thành [REDACTED] (mức bảo thủ tối đa).
 * - SENSITIVE_ONLY (mặc định khi chạy Docker): giữ lại thông tin phục vụ debug trên giao diện Web,
 *   nhưng tự động quét và che [REDACTED] mọi từ khóa nhạy cảm ở cả Header, tham số Query trên URL và thân JSON.
 */
public final class TestResultMapper {
    public enum RedactionMode {
        FULL,
        SENSITIVE_ONLY
    }

    private static final String REDACTED = "[REDACTED]";
    /** Cắt gọn văn bản phản hồi dài quá 8 KB để tránh làm phình cột JSONB trong DB và làm lag trình duyệt. */
    private static final int MAX_DIAGNOSTIC_TEXT_LENGTH = 8192;
    private static final ObjectMapper PARSER = new ObjectMapper();
    /** 10 từ khóa nhạy cảm được quét không phân biệt hoa/thường và bỏ qua dấu '-' hoặc '_' khi che bí mật. */
    private static final Set<String> SENSITIVE_KEY_FRAGMENTS = Set.of(
            "authorization", "cookie", "token", "secret", "password", "passwd", "apikey", "api_key", "credential", "privatekey"
    );

    private final Clock clock;
    private final RedactionMode mode;

    public TestResultMapper(Clock clock) {
        this(clock, RedactionMode.FULL);
    }

    public TestResultMapper(Clock clock, RedactionMode mode) {
        if (clock == null) {
            throw new IllegalArgumentException("Execution clock is required");
        }
        this.clock = clock;
        this.mode = mode == null ? RedactionMode.FULL : mode;
    }

    /** Chuyển StepResult thô thành TestResult đã kiểm tra tính nhất quán và che ẩn toàn bộ dữ liệu bí mật. */
    public TestResult map(UUID testRunId, UUID testCaseId, String name, String testType, StepResult step) {
        if (step == null || step.status() == null || testCaseId == null
                || !testCaseId.toString().equals(step.stepId())) {
            throw new IllegalArgumentException("Result identity must match the executed step");
        }
        var status = TestResult.Status.valueOf(step.status().name());
        var response = step.response();
        var evaluation = step.evaluation();
        boolean evaluated = status == TestResult.Status.PASSED || status == TestResult.Status.FAILED;
        if (evaluated && (response == null || response.error() != null || evaluation == null
                || evaluation.passed() != (status == TestResult.Status.PASSED))) {
            throw new IllegalArgumentException("Completed result requires consistent HTTP and assertion evidence");
        }
        if (status == TestResult.Status.SKIPPED
                && (step.request() != null || response != null || evaluation != null)) {
            throw new IllegalArgumentException("Skipped result cannot contain execution evidence");
        }

        JsonNode requestSnapshot = buildRequestSnapshot(step);
        JsonNode responseSnapshot = buildResponseSnapshot(response);
        List<AssertionResult> rules = buildAssertionResults(evaluated, evaluation);

        String error = switch (status) {
            case PASSED -> null;
            case FAILED -> buildFailureSummary(rules);
            case ERROR -> mode == RedactionMode.SENSITIVE_ONLY && step.error() != null && !step.error().isBlank()
                    ? step.error()
                    : "Execution could not complete";
            case SKIPPED -> "Skipped after previous step failure";
        };
        return new TestResult(testRunId, testCaseId, name, testType, status,
                response == null ? null : response.statusCode(),
                response == null ? null : response.responseTimeMs(), requestSnapshot,
                responseSnapshot, rules, error, clock.instant());
    }

    private JsonNode buildRequestSnapshot(StepResult step) {
        if (step.request() == null) {
            return null;
        }
        ObjectNode node = JsonNodeFactory.instance.objectNode();
        if (mode == RedactionMode.FULL) {
            node.put("url", REDACTED);
            node.put("method", step.request().method().name());
            node.putObject("headers");
            node.put("body", REDACTED);
            return node;
        }
        node.put("url", sanitizeUri(step.request().uri()));
        node.put("method", step.request().method().name());
        node.set("headers", sanitizeHeaders(step.request().headers()));
        if (step.request().body() != null) {
            node.set("body", sanitizeJson(step.request().body()));
        } else {
            node.putNull("body");
        }
        return node;
    }

    private JsonNode buildResponseSnapshot(com.platform.worker.model.HttpResponseData response) {
        if (response == null || response.statusCode() == null) {
            return null;
        }
        ObjectNode node = JsonNodeFactory.instance.objectNode();
        if (mode == RedactionMode.FULL) {
            node.put("statusCode", response.statusCode());
            node.putObject("headers");
            node.put("body", REDACTED);
            return node;
        }
        node.put("statusCode", response.statusCode());
        node.set("headers", sanitizeHeaders(response.headers()));
        node.set("body", sanitizeResponseBody(response.body()));
        return node;
    }

    private List<AssertionResult> buildAssertionResults(
            boolean evaluated,
            com.platform.worker.assertion.AssertionEngine.Evaluation evaluation
    ) {
        if (!evaluated) {
            return List.of();
        }
        if (mode == RedactionMode.FULL) {
            return evaluation.assertionResults().stream()
                    .map(rule -> new AssertionResult(rule.ruleId(), rule.type(), rule.passed(),
                            JsonNodeFactory.instance.textNode(REDACTED),
                            JsonNodeFactory.instance.textNode(REDACTED),
                            rule.passed() ? "Assertion passed" : "Assertion failed"))
                    .toList();
        }
        return evaluation.assertionResults().stream()
                .map(rule -> new AssertionResult(
                        rule.ruleId(),
                        rule.type(),
                        rule.passed(),
                        sanitizeJson(rule.expected()),
                        sanitizeJson(rule.actual()),
                        rule.message()))
                .toList();
    }

    private String buildFailureSummary(List<AssertionResult> rules) {
        if (mode == RedactionMode.SENSITIVE_ONLY) {
            return rules.stream()
                    .filter(r -> !r.passed())
                    .map(r -> r.type() + ": " + r.message())
                    .findFirst()
                    .orElse("One or more assertions failed");
        }
        return "One or more assertions failed";
    }

    /** Che giá trị các tham số truy vấn nhạy cảm trên URL (VD: ?api_key=abc -> ?api_key=[REDACTED]). */
    private static String sanitizeUri(URI uri) {
        if (uri == null) {
            return null;
        }
        String rawQuery = uri.getRawQuery();
        if (rawQuery == null || rawQuery.isEmpty()) {
            return uri.toString();
        }
        String[] parts = rawQuery.split("&", -1);
        StringBuilder safeQuery = new StringBuilder();
        for (int i = 0; i < parts.length; i++) {
            if (i > 0) {
                safeQuery.append('&');
            }
            int eq = parts[i].indexOf('=');
            if (eq > 0) {
                String key = parts[i].substring(0, eq);
                if (isSensitiveKey(key)) {
                    safeQuery.append(key).append('=').append(REDACTED);
                } else {
                    safeQuery.append(parts[i]);
                }
            } else {
                safeQuery.append(parts[i]);
            }
        }
        String full = uri.toString();
        int qIdx = full.indexOf('?');
        return qIdx < 0 ? full : full.substring(0, qIdx + 1) + safeQuery;
    }

    /** Che giá trị các tiêu đề HTTP nhạy cảm (VD: Authorization, X-Api-Token, Cookie -> [REDACTED]). */
    private static ObjectNode sanitizeHeaders(java.util.Map<String, List<String>> headers) {
        ObjectNode node = JsonNodeFactory.instance.objectNode();
        if (headers == null) {
            return node;
        }
        headers.forEach((name, values) -> {
            if (isSensitiveKey(name)) {
                node.put(name, REDACTED);
            } else if (values == null || values.isEmpty()) {
                node.put(name, "");
            } else if (values.size() == 1) {
                node.put(name, values.get(0));
            } else {
                ArrayNode arr = node.putArray(name);
                values.forEach(arr::add);
            }
        });
        return node;
    }

    /** Nếu phản hồi là JSON thì duyệt cây che các trường nhạy cảm; nếu là văn bản thường thì cắt gọn tối đa 8 KB. */
    private static JsonNode sanitizeResponseBody(String body) {
        if (body == null) {
            return JsonNodeFactory.instance.nullNode();
        }
        String trimmed = body.trim();
        if (!trimmed.isEmpty() && (trimmed.startsWith("{") || trimmed.startsWith("["))) {
            try {
                return sanitizeJson(PARSER.readTree(trimmed));
            } catch (JsonProcessingException ignored) {
                // Fall back to bounded plain text representation
            }
        }
        if (body.length() > MAX_DIAGNOSTIC_TEXT_LENGTH) {
            return JsonNodeFactory.instance.textNode(body.substring(0, MAX_DIAGNOSTIC_TEXT_LENGTH) + "...[truncated]");
        }
        return JsonNodeFactory.instance.textNode(body);
    }

    /** Duyệt đệ quy toàn bộ đối tượng/mảng JSON để thay mọi trường có tên nhạy cảm thành [REDACTED]. */
    private static JsonNode sanitizeJson(JsonNode node) {
        if (node == null) {
            return null;
        }
        if (node.isObject()) {
            ObjectNode copy = JsonNodeFactory.instance.objectNode();
            node.fields().forEachRemaining(entry -> {
                if (isSensitiveKey(entry.getKey())) {
                    copy.put(entry.getKey(), REDACTED);
                } else {
                    copy.set(entry.getKey(), sanitizeJson(entry.getValue()));
                }
            });
            return copy;
        }
        if (node.isArray()) {
            ArrayNode copy = JsonNodeFactory.instance.arrayNode();
            node.forEach(item -> copy.add(sanitizeJson(item)));
            return copy;
        }
        return node.deepCopy();
    }

    /** Kiểm tra tên trường/header/query có chứa từ khóa nhạy cảm hay không (chuẩn hóa chữ thường, bỏ '-' và '_'). */
    private static boolean isSensitiveKey(String key) {
        if (key == null) {
            return false;
        }
        String normalized = key.toLowerCase(Locale.ROOT).replace("-", "").replace("_", "");
        for (String fragment : SENSITIVE_KEY_FRAGMENTS) {
            String cleanFragment = fragment.replace("_", "");
            if (normalized.contains(cleanFragment)) {
                return true;
            }
        }
        return false;
    }
}
