# PERSON 3 IMPLEMENTATION PLAN
## OpenAPI Automated Testing Platform — Platform Backend & Web UI

Tài liệu này xác định hiện trạng, kế hoạch triển khai chi tiết và lộ trình phát triển cho **Người 3 (Platform Backend & Web UI)**.

---

## 1. Hiện trạng hệ thống (Current Architecture & Existing Implementation)

### 1.1. Cấu trúc hiện tại
- **Monorepo / Multi-module Maven**:
  - `backend`: Spring Boot 3.3.4 (Java 21), Spring Data JPA, Flyway, PostgreSQL Driver, Spring AMQP (RabbitMQ), Swagger Parser, Lombok. Hiện chỉ có `BackendApplication.java` và migration Flyway `V1__init_schema.sql`.
  - `worker`: Hoàn chỉnh bởi Người 2 với 621 Unit/Integration Tests pass 100%. Worker hỗ trợ WebClient HTTP Runner, Retry, Response Extraction, Variable Resolution, Assertion Engine (Status, Header, Response Time, JsonPath, JsonSchema Draft 7), và lưu kết quả theo streaming vào bảng `test_results`.
  - `sample-api`: Service Spring Boot API mẫu cho kiểm thử.
  - `frontend`: React 18 + TypeScript + Vite, cấu hình Tailwind/CSS cơ bản, `lucide-react`, `react-router-dom`, `axios`. Đang ở mức skeleton giao diện chào mừng.
  - `docs/`: Chứa các tài liệu ERD, DDL (`docs/database/`), API Contracts (`testcase-contract.md`, `execution-contract.md`, `result-contract.md`), Phân chia nhiệm vụ (`tasks-division.md`).

### 1.2. Đánh giá tính tương thích và thiếu sót (Audit)
1. **Database**:
   - `V1__init_schema.sql` đã tạo 12 bảng: `users`, `projects`, `project_members`, `environments`, `environment_variables`, `api_specs`, `api_operations`, `test_suites`, `test_cases`, `test_runs`, `test_results`, `ai_suggestions`.
   - **Cần bổ sung (V2 Migration)**:
     - Quan hệ nhiều-nhiều (N:M) giữa `test_suites` và `test_cases`: Bảng `test_suite_test_cases (id UUID PRIMARY KEY, suite_id UUID, test_case_id UUID, order_index INT, UNIQUE(suite_id, test_case_id))`.
     - Cột `skipped_tests` (INT DEFAULT 0), `duration_ms` (BIGINT DEFAULT 0) trong bảng `test_runs`.
     - Chỉ mục (Index) bổ sung để tăng tốc truy vấn Dashboard, TestRun và Report.
2. **Backend**:
   - Chưa có các tầng Controller, Service, Repository, DTO cho: Auth (JWT/Security), Project, Environment, Variable, TestSuite, TestCase, TestRun, TestResult, Dashboard, Report.
   - Chưa có RabbitMQ Producer gửi `TestExecutionJob` tới `test.exchange` (`test.execution.key`).
   - Cần cơ chế cập nhật trạng thái `TestRun` (`QUEUED` -> `RUNNING` -> `COMPLETED` / `FAILED` / `CANCELLED`) và đồng bộ thống kê khi Worker lưu `test_results`.
3. **Frontend**:
   - Cần cấu trúc ứng dụng hoàn chỉnh: Auth context, Router bảo vệ (Protected Routes), Layout với Sidebar & Header, Quản lý Project, Môi trường & Biến (kèm ẩn/hiện Secret), Test Suites, Quản lý Test Cases, Kích hoạt Test Run (chọn Environment + Suite), Chi tiết Test Run theo thời gian thực (real-time polling hoặc cập nhật liên tục), Dashboard trực quan với thẻ chỉ số và biểu đồ phân phối, Báo cáo kiểm thử (Reports).

---

## 2. Kế hoạch triển khai theo từng Phase

### Phase 1 & 2: Database & Flyway Migration
- Tạo migration `V2__platform_enhancements.sql`:
  - Tạo bảng `test_suite_test_cases` (hỗ trợ N:M quan hệ giữa Suite và TestCase).
  - Thêm `skipped_tests INT DEFAULT 0` và `duration_ms BIGINT DEFAULT 0` vào `test_runs`.
  - Tạo các index tối ưu: `idx_suite_tc_suite_id`, `idx_suite_tc_case_id`, `idx_test_runs_env_id`, `idx_test_runs_suite_id`, `idx_test_runs_status`.
- Xây dựng các Entity JPA tương ứng (sử dụng `@JdbcTypeCode(SqlTypes.JSON)` hoặc Hypersistence cho các cột JSONB).

### Phase 3: Quản lý Dự án (Project API & Security Ownership)
- REST Endpoints:
  - `POST /api/projects`
  - `GET /api/projects`
  - `GET /api/projects/{id}`
  - `PUT /api/projects/{id}`
  - `DELETE /api/projects/{id}`
- Hỗ trợ phân quyền người sở hữu (`created_by`), kiểm soát truy cập và chia sẻ `project_members`.

### Phase 4 & 5: Môi trường & Biến môi trường (Environment & Variable API)
- REST Endpoints:
  - `POST /api/projects/{projectId}/environments`
  - `GET /api/projects/{projectId}/environments`
  - `GET /api/environments/{id}`
  - `PUT /api/environments/{id}`
  - `DELETE /api/environments/{id}`
  - `POST /api/environments/{id}/variables`
  - `GET /api/environments/{id}/variables`
  - `PUT /api/variables/{id}`
  - `DELETE /api/variables/{id}`
- Bảo mật: Biến đánh dấu `is_secret = true` sẽ được mask thành `********` khi trả về UI danh sách, trừ khi có yêu cầu giải mã hợp lệ hoặc khi xuất sang Worker payload.

### Phase 6: Quản lý Test Suite & Test Case
- REST Endpoints:
  - `POST /api/projects/{projectId}/suites`
  - `GET /api/projects/{projectId}/suites`
  - `GET /api/suites/{id}`
  - `PUT /api/suites/{id}`
  - `DELETE /api/suites/{id}`
  - `POST /api/suites/{suiteId}/test-cases`
  - `DELETE /api/suites/{suiteId}/test-cases/{testCaseId}`
  - `GET /api/suites/{suiteId}/test-cases`
  - Thêm API quản lý TestCase trực tiếp cho Project (`GET /api/projects/{projectId}/test-cases`, `POST /api/projects/{projectId}/test-cases`).

### Phase 7 & 8: Test Run Engine & RabbitMQ Orchestration
- REST Endpoints:
  - `POST /api/test-runs` (Tạo và trigger run)
  - `GET /api/test-runs` (Lọc theo project, suite, environment, status)
  - `GET /api/test-runs/{id}` (Chi tiết tiến độ)
  - `POST /api/test-runs/{id}/cancel` (Hủy run)
- Quy trình kích hoạt:
  1. Validate `projectId`, `suiteId`, `environmentId`.
  2. Lấy danh sách test cases thuộc suite (theo `order_index`).
  3. Lấy biến môi trường của `environment` (giải mã secret value để gửi cho worker).
  4. Tạo bản ghi `TestRun` trạng thái `QUEUED`, `total_tests = N`.
  5. Đóng gói message theo đúng `docs/api-contract/execution-contract.md`:
     - `jobId`, `testRunId`, `projectId`, `environment: { id, name, baseUrl, variables }`, `settings: { timeoutMs, maxRetries, concurrency, stopOnFirstFailure }`, `testCases: [ ... ]`.
  6. Publish tới RabbitMQ Exchange `test.exchange` với Routing Key `test.execution.key`.

### Phase 9 & 10: Xử lý Kết quả Thực thi & Quản lý Vòng đời Test Run
- Khi Worker chạy từng step, nó lưu `TestResultEntity` vào bảng `test_results`.
- Backend cung cấp Service giám sát / cập nhật trạng thái `TestRun`:
  - Đếm số lượng kết quả đã lưu (`passed_tests`, `failed_tests`, `skipped_tests`).
  - Chuyển trạng thái `QUEUED` -> `RUNNING` khi có kết quả đầu tiên hoặc khi gửi job.
  - Khi tổng số kết quả = `total_tests` (hoặc timeout/stop on failure): cập nhật `COMPLETED` (nếu không có fail) hoặc `FAILED` (nếu có fail), ghi nhận `finished_at` và `duration_ms`.
  - Hỗ trợ atomic database update để chống race condition.

### Phase 11: Test Result API
- `GET /api/test-runs/{id}/results`: Trả về danh sách chi tiết các test results kèm metrics tổng hợp (total, passed, failed, skipped, passRate, response time, request/response payload, assertion details).

### Phase 12 & 13: Dashboard & Báo cáo (Reports API)
- `GET /api/projects/{projectId}/dashboard`:
  - `totalTestCases`, `totalRuns`, `passedTests`, `failedTests`, `passRate`, `averageExecutionTime`, `recentRuns`, `testTypeDistribution`.
- `GET /api/projects/{projectId}/reports`:
  - Danh sách các đợt chạy có thể xuất báo cáo.
- `GET /api/test-runs/{id}/report`:
  - Báo cáo phân tích chuyên sâu: phân loại lỗi (status code mismatch, timeout, schema violation, assertion failed), P95 latency, danh sách test case thất bại và thông báo lỗi.

### Phase 14 – 22: Kiến trúc Giao diện Web (Frontend)
- Cấu trúc thư mục:
  - `frontend/src/api/`: Axios client có interceptor gắn Bearer Token, API functions cho từng module.
  - `frontend/src/context/`: AuthContext, ProjectContext.
  - `frontend/src/components/`: Layout (Navbar, Sidebar), Modal, Toast, Badge, ProgressBar, MetricCard, CodeViewer.
  - `frontend/src/pages/`:
    - `Login` & `Register`
    - `Projects`: Danh sách & Modal tạo mới dự án
    - `ProjectDetail`: Layout dự án với thanh menu phụ
    - `Dashboard`: Biểu đồ, thẻ thống kê, danh sách chạy gần đây
    - `Environments`: Danh sách môi trường, form quản lý biến với nút ẩn/hiện mật khẩu
    - `TestSuites`: Danh sách Suite, tạo Suite, gán TestCase
    - `TestCases`: Xem danh sách test cases đã sinh
    - `TestRuns`: Lịch sử các lần chạy kiểm thử
    - `TestRunDetail`: Chi tiết thời gian thực, tiến độ chạy, thanh tiến trình xanh/đỏ, xem chi tiết từng request/response và kết quả assertion
    - `Reports`: Báo cáo phân tích chuyên sâu
- UI/UX: Giao diện dark-mode thanh lịch, trạng thái màu sắc chuẩn (`PASSED` xanh lá, `FAILED` đỏ, `RUNNING` xanh dương, `QUEUED` vàng hổ phách, `CANCELLED` xám).

### Phase 23 – 25: Xử lý Lỗi, Validation & Security
- `GlobalExceptionHandler` với `@RestControllerAdvice` trả về cấu trúc lỗi chuẩn RFC 7807 / format thống nhất: `timestamp`, `status`, `error`, `message`, `path`.
- Jakarta Validation (`@NotBlank`, `@Size`, `@Pattern`, `@NotNull`).
- Spring Security cấu hình stateless với JWT Bearer Authentication, BCrypt password hashing.

### Phase 26 – 30: Testing, Tích hợp & Tài liệu
- Viết Unit Tests cho Services và Controllers (JUnit 5 + Mockito).
- Kiểm tra build `mvn clean test` cho cả `backend` và `worker`.
- Kiểm tra build frontend `npm run build`.
- Tạo tài liệu `docs/development/person3-implementation.md`.

---

## 3. Bản đồ Dependencies & Contracts
```text
React Frontend (Vite)
       │ HTTP / JSON (JWT)
       ▼
Spring Boot Platform Backend (Port 8080)
       ├── Flyway Migration (V1 + V2)
       ├── PostgreSQL (Tables: users, projects, environments, test_suites, test_runs, test_results, etc.)
       └── RabbitMQ Template (Exchange: test.exchange, Routing: test.execution.key)
              │
              ▼
RabbitMQ Broker (test.execution.queue)
              │
              ▼
Test Execution Worker (Spring Boot Worker)
              │
              ▼
PostgreSQL (test_results)
              │
              ▼
Backend Aggregator & Dashboard
```
