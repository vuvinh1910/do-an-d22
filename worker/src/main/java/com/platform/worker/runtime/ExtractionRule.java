package com.platform.worker.runtime;

import com.fasterxml.jackson.annotation.JsonInclude;

/**
 * Khuôn dữ liệu mô tả một quy tắc trích xuất biến nối chuỗi sau khi chạy API bước trước:
 * - source = "BODY": dùng jsonPath để lấy giá trị trong thân JSON phản hồi (VD: $.id).
 * - source = "HEADER": dùng headerName để lấy giá trị từ tiêu đề HTTP phản hồi (VD: Content-Type).
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record ExtractionRule(String variableName, String source, String jsonPath,
                             String headerName, String description) {
}