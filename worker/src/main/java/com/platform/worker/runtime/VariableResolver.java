package com.platform.worker.runtime;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import com.platform.worker.model.TestCaseRequest;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * Bộ nội suy (điền giá trị) biến môi trường và biến nối chuỗi có cú pháp {{ten_bien}}.
 * Chỉ thay thế đúng một lượt (single-pass), không thay thế đệ quy nhiều lớp để tránh vòng lặp vô hạn
 * hoặc vô tình thực thi giá trị dữ liệu trả về từ API đích như một biểu thức biến.
 */
public final class VariableResolver {
    private static final Pattern VARIABLE = Pattern.compile("\\{\\{([^{}]+)}}");
    /** Giới hạn tối đa 1 triệu ký tự cho mỗi chuỗi sau khi thế biến nhằm chống tràn bộ nhớ RAM. */
    public static final int DEFAULT_MAX_TEXT_CHARACTERS = 1_000_000;
    private final int maxTextCharacters;

    public VariableResolver() {
        this(DEFAULT_MAX_TEXT_CHARACTERS);
    }

    /** Cho phép cấu hình giới hạn số ký tự tối đa trên mỗi giá trị văn bản. */
    public VariableResolver(int maxTextCharacters) {
        if (maxTextCharacters < 1) {
            throw new IllegalArgumentException("Text limit must be positive");
        }
        this.maxTextCharacters = maxTextCharacters;
    }

    /** Thế toàn bộ biến {{...}} trong path, headers, pathParams, queryParams và body của một TestCaseRequest. */
    public TestCaseRequest resolve(TestCaseRequest request, RuntimeContext context) {
        if (request == null || context == null) {
            throw new IllegalArgumentException("Request template and runtime context are required");
        }
        var budget = new JsonBudget();
        Map<String, JsonNode> query = new LinkedHashMap<>();
        request.queryParams().forEach((key, value) -> query.put(key, json(value, context, budget, 0)));
        return new TestCaseRequest(request.method(), text(request.path(), context),
                strings(request.headers(), context), strings(request.pathParams(), context),
                query, json(request.body(), context, budget, 0));
    }

    /**
     * Thế biến bên trong một chuỗi văn bản (VD: "/api/v1/users/{{createdUserId}}").
     * Chỉ chấp nhận giá trị đơn khác null (chuỗi, số, boolean) để ghép vào text, không ép object/mảng thành chuỗi gây sai định dạng.
     */
    public String text(String template, RuntimeContext context) {
        if (template == null || context == null) {
            throw new IllegalArgumentException("Text template and runtime context are required");
        }
        var matcher = VARIABLE.matcher(template);
        var result = new StringBuilder();
        int end = 0;
        while (matcher.find()) {
            appendLiteral(result, template, end, matcher.start());
            JsonNode value = context.require(matcher.group(1));
            if (!value.isValueNode() || value.isNull() || value.isBinary() || value.isPojo()) {
                throw new IllegalArgumentException("Text interpolation requires a non-null JSON scalar");
            }
            String replacement = value.asText();
            checkTextLength((long) result.length() + replacement.length());
            result.append(replacement);
            end = matcher.end();
        }
        appendLiteral(result, template, end, template.length());
        return result.toString();
    }

    private void appendLiteral(StringBuilder target, String source, int start, int end) {
        checkTextLength((long) target.length() + end - start);
        int open = source.indexOf("{{", start);
        int close = source.indexOf("}}", start);
        if ((open >= start && open + 2 <= end) || (close >= start && close + 2 <= end)) {
            throw new IllegalArgumentException("Malformed runtime variable template");
        }
        target.append(source, start, end);
    }

    private void checkTextLength(long length) {
        if (length > maxTextCharacters) {
            throw new IllegalArgumentException("Resolved text exceeds character limit");
        }
    }

    private Map<String, String> strings(Map<String, String> source, RuntimeContext context) {
        Map<String, String> result = new LinkedHashMap<>();
        source.forEach((key, value) -> result.put(key, text(value, context)));
        return result;
    }

    /**
     * Duyệt cây JSON để thế biến mà vẫn bảo toàn kiểu dữ liệu gốc:
     * - Nếu cả giá trị của trường JSON chỉ chứa duy nhất 1 biểu thức {{ten_bien}} (matcher.matches()),
     *   trả về đúng kiểu gốc (VD: "age": "{{userAge}}" -> "age": 25 dạng số nguyên, hoặc boolean/object/mảng).
     * - Nếu biến nằm ghép lẫn trong đoạn chữ (VD: "Bearer {{token}}"), dùng text() để ghép thành chuỗi.
     */
    private JsonNode json(JsonNode node, RuntimeContext context, JsonBudget budget, int depth) {
        if (node == null) {
            return null;
        }
        if (node.isTextual()) {
            var matcher = VARIABLE.matcher(node.textValue());
            if (matcher.matches()) {
                // Khớp trọn vẹn 1 biến -> giữ nguyên kiểu JSON gốc và tính vào ngân sách nút JSON
                var value = context.require(matcher.group(1));
                budget.tree(value, depth);
                return value;
            }
            budget.node(depth);
            return JsonNodeFactory.instance.textNode(text(node.textValue(), context));
        }
        budget.node(depth);
        if (node.isObject()) {
            var result = JsonNodeFactory.instance.objectNode();
            node.fields().forEachRemaining(entry -> result.set(entry.getKey(),
                    json(entry.getValue(), context, budget, depth + 1)));
            return result;
        }
        if (node.isArray()) {
            var result = JsonNodeFactory.instance.arrayNode();
            node.forEach(value -> result.add(json(value, context, budget, depth + 1)));
            return result;
        }
        return node.deepCopy();
    }

    /**
     * Bộ đếm giới hạn cấu trúc JSON (tối đa 10.000 nút và độ sâu lồng nhau 256 cấp)
     * nhằm chống dữ liệu JSON phình quá lớn gây tràn bộ nhớ hoặc StackOverflow.
     */
    private final class JsonBudget {
        private int nodes;

        void node(int depth) {
            if (++nodes > 10000 || depth > 256) {
                throw new IllegalArgumentException("Resolved JSON exceeds structure limits");
            }
        }

        void tree(JsonNode value, int depth) {
            node(depth);
            if (value.isTextual()) {
                checkTextLength(value.textValue().length());
            }
            if (value.isContainerNode()) {
                for (JsonNode child : value) {
                    tree(child, depth + 1);
                }
            }
        }
    }
}