# Backend Module (Spring Boot Core)

Module này đảm nhận logic chính của nền tảng:
- Quản lý User, Project, Environment, Variables (Member 3)
- Upload, Parse OpenAPI JSON/YAML thành ApiOperation (Member 1)
- Sinh kịch bản kiểm thử (Rule-based Test Generation) (Member 1)
- Lập lịch và đẩy Job chạy test vào RabbitMQ (Member 3)
- Báo cáo và thống kê kết quả (Member 3)

## Cấu trúc package dự kiến (Modular Monolith):
```text
backend/src/main/java/com/platform/
├── auth/            # Authentication & JWT
├── project/         # Quản lý dự án & thành viên
├── environment/     # Quản lý môi trường (Dev, Staging, Prod) & Biến
├── openapi/         # Ingestion, Swagger/OpenAPI Parser, Schema extractor
├── testgenerator/   # Rule-based Test Case Generation Engine
├── testrun/         # Quản lý Test Suite, Test Run lifecycle & RabbitMQ Producer
└── report/          # Analytics, Báo cáo & Thống kê
```

## Sử dụng các service của Người 1

1. `OpenApiImportService.importSpec(projectId, filename, rawContent)` kiểm tra đặc tả OpenAPI 3.0/3.1 và lưu file gốc cùng danh sách operation. `projectId` phải thuộc một project đã có trong PostgreSQL.
2. `TestGeneratorService.generateValid(operationId, suiteId, orderIndex)` sinh một ca hợp lệ. `generateCases(operationId, suiteId, firstOrderIndex)` sinh cả ca hợp lệ, ca biên và ca lỗi cho một operation. Cả hai dùng UUID của bản ghi `ApiOperation`. `suiteId` có thể bỏ trống.
3. `TestCaseChainService.configure(steps, firstOrderIndex)` lưu thứ tự và quy tắc trích xuất. Ví dụ, bước tạo user đặt biến `userId` từ JSONPath `$.id`. Bước đọc user gắn biến đó vào `/pathParams/id` trong request template.

Generator đọc tên trường và ràng buộc từ OpenAPI. Bộ sinh dùng schema của body JSON và các tham số bắt buộc để tạo request hợp lệ. Ca biên và ca lỗi áp dụng cho body và tham số kiểu đơn trong path, query, header. Với path, bộ sinh giữ đủ tham số để Worker tạo được URL. Ca `NEGATIVE` hiện kiểm tra giá trị ngoài `enum`.

Assertion schema phản hồi dùng Draft 7. Khi không thể sinh payload hợp lệ hoặc chuyển schema sang dialect Worker hỗ trợ, service báo lỗi trước khi lưu. Kiểm tra các service bằng `mvn -pl backend test` từ thư mục gốc.
