package com.platform.worker.runtime;

import com.fasterxml.jackson.databind.JsonNode;
import com.platform.worker.model.ModelSnapshots;

import java.util.HashMap;
import java.util.Map;

/**
 * Bộ nhớ biến tạm ("tờ giấy nháp") thuộc riêng một lần chạy kiểm thử (Test Run).
 * Cố tình KHÔNG gắn @Component (Singleton Bean) mà phải khởi tạo mới cho từng phiên chạy,
 * nhằm cách ly hoàn toàn biến môi trường và biến nối chuỗi khi nhiều phiên chạy song song cùng lúc.
 */
public final class RuntimeContext {
    private final Map<String, JsonNode> values = new HashMap<>();

    public RuntimeContext(Map<String, JsonNode> initial) {
        putAll(initial);
    }

    /** Lấy bản sao sâu (deepCopy) giá trị biến theo tên; ném lỗi ngay nếu biến chưa được khai báo hoặc chưa trích xuất. */
    public JsonNode require(String name) {
        if (!values.containsKey(name)) {
            throw new IllegalArgumentException("Runtime variable is missing");
        }
        return ModelSnapshots.json(values.get(name));
    }

    /**
     * Nạp thêm tập biến mới vào ngữ cảnh theo kiểu nguyên tử (chuẩn bị và kiểm tra đủ bản sao trước rồi mới ghi vào map).
     */
    public void putAll(Map<String, JsonNode> additions) {
        if (additions == null || additions.entrySet().stream().anyMatch(entry ->
                entry.getKey() == null || entry.getKey().isBlank() || entry.getValue() == null)) {
            throw new IllegalArgumentException("Runtime variables require non-blank names and JSON values");
        }
        Map<String, JsonNode> copies = new HashMap<>();
        additions.forEach((key, value) -> copies.put(key, ModelSnapshots.json(value)));
        values.putAll(copies);
    }
}