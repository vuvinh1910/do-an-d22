# Person 3 Implementation Documentation
## Platform Backend, Web UI, Reports & Sample API

Tài liệu tổng hợp toàn bộ phần triển khai của **Người 3 (Platform Backend & Web UI)** trong hệ thống **OpenAPI Automated Testing Platform**.

---

## 1. Kiến trúc & Tích hợp

```text
React Web UI (Vite :3000)
   │  HTTP / JSON (JWT Bearer)
   ▼
Spring Boot Platform Backend (:8080)
   ├── Flyway Migrations (V1 + V2) ──▶ PostgreSQL 16 (:5432)
   ├── Spring Security (JWT + BCrypt + Ownership check)
   └── RabbitTemplate (test.exchange / test.execution.key)
          │
          ▼
RabbitMQ Broker (:5672) ──▶ test.execution.queue
          │
          ▼
Test Execution Worker (Người 2)
   ├── Executes HTTP requests against target (e.g., sample-api :8088)
   ├── Evaluates assertions & extractions
   └── Persists TestResultEntity into PostgreSQL (test_results)
          │
          ▼
Backend Aggregator (TestRunService / TestResultService / DashboardService / ReportService)
   └── Syncs TestRun status (QUEUED -> RUNNING -> COMPLETED / FAILED / CANCELLED)
```

---

## 2. Database & Flyway Migrations

- [V1__init_schema.sql](file:///c:/Users/Administrator/Downloads/doantotnghiep/do-an-d22/backend/src/main/resources/db/migration/V1__init_schema.sql): 12 bảng nền tảng (`users`, `projects`, `project_members`, `environments`, `environment_variables`, `api_specs`, `api_operations`, `test_suites`, `test_cases`, `test_runs`, `test_results`, `ai_suggestions`).
- [V2__platform_enhancements.sql](file:///c:/Users/Administrator/Downloads/doantotnghiep/do-an-d22/backend/src/main/resources/db/migration/V2__platform_enhancements.sql):
  - Bảng `test_suite_test_cases` hỗ trợ quan hệ N:M giữa `test_suites` và `test_cases` kèm `order_index` và `UNIQUE(suite_id, test_case_id)`.
  - Bổ sung `is_active`, `updated_at` cho `environments`; `created_at`, `updated_at` cho `environment_variables`; `updated_at` cho `test_suites`; `project_id`, `updated_at` cho `test_cases`.
  - Bổ sung `skipped_tests`, `duration_ms` và index (`project_id`, `environment_id`, `suite_id`, `status`, `created_at`) cho `test_runs`.

---

## 3. REST APIs đã triển khai (`backend/`)

### 3.1. Authentication (`/api/auth`)
- `POST /api/auth/register` — Đăng ký tài khoản, trả về JWT token.
- `POST /api/auth/login` — Đăng nhập email/password, trả về JWT token.
- `GET /api/auth/me` — Lấy thông tin user đang đăng nhập.

### 3.2. Projects (`/api/projects`)
- `POST /api/projects` — Tạo project mới (gán người tạo làm `OWNER` trong `project_members`).
- `GET /api/projects` — Danh sách project mà user có quyền truy cập.
- `GET /api/projects/{id}` — Chi tiết project + thống kê số lượng env, suite, test case, run.
- `PUT /api/projects/{id}` — Cập nhật tên/mô tả project.
- `DELETE /api/projects/{id}` — Xóa project (chỉ owner).

### 3.3. Environments & Variables
- `POST /api/projects/{projectId}/environments` — Tạo environment (`baseUrl` validate `http://` hoặc `https://`, hỗ trợ `isDefault`).
- `GET /api/projects/{projectId}/environments` — Danh sách environment theo project.
- `GET /api/environments/{id}`, `PUT /api/environments/{id}`, `DELETE /api/environments/{id}` — Xem/Sửa/Xóa environment.
- `POST /api/environments/{id}/variables` — Tạo biến môi trường (hỗ trợ `isSecret`).
- `GET /api/environments/{id}/variables?reveal=false` — Lấy biến môi trường (mặc định mask `********` cho `isSecret = true`).
- `PUT /api/variables/{id}`, `DELETE /api/variables/{id}` — Cập nhật/Xóa biến môi trường (không ghi đè secret nếu client gửi `********`).

### 3.4. Test Suites, Test Cases & OpenAPI Explorer
- `POST /api/projects/{projectId}/suites`, `GET /api/projects/{projectId}/suites`, `GET /api/suites/{id}`, `PUT /api/suites/{id}`, `DELETE /api/suites/{id}` — CRUD Test Suite.
- `POST /api/suites/{suiteId}/test-cases`, `DELETE /api/suites/{suiteId}/test-cases/{testCaseId}`, `GET /api/suites/{suiteId}/test-cases` — Quản lý thành viên TestCase trong Suite (kiểm tra cùng project, chống trùng lặp).
- `POST /api/projects/{projectId}/test-cases`, `GET /api/projects/{projectId}/test-cases`, `GET /api/test-cases/{id}`, `DELETE /api/test-cases/{id}` — Quản lý TestCase.
- `GET /api/projects/{projectId}/specs`, `GET /api/specs/{specId}/operations`, `GET /api/projects/{projectId}/operations` — Read-only Explorer hiển thị cây OpenAPI endpoints từ `api_specs` và `api_operations`.

### 3.5. Test Runs & Results (`/api/test-runs` và alias `/api/v1/test-runs`)
- `POST /api/test-runs` (hoặc `/api/v1/test-runs`) — Tạo `TestRun` (`QUEUED`), đóng gói `JobPayload` khớp `docs/api-contract/execution-contract.md` (kèm biến môi trường đã giải mã secret) và publish tới `test.exchange` (`test.execution.key`), chuyển trạng thái `RUNNING`.
- `GET /api/test-runs?projectId={projectId}` — Lịch sử các đợt chạy (tự động đồng bộ tiến độ từ `test_results`).
- `GET /api/test-runs/{id}` — Chi tiết tiến độ một đợt chạy.
- `GET /api/test-runs/{id}/results` — Đồng bộ và trả về danh sách `TestResult` chi tiết kèm request/response/assertion details.
- `POST /api/test-runs/{id}/rerun` — Tạo và kích hoạt lại một lần chạy mới với cùng suite & environment.
- `POST /api/test-runs/{id}/cancel` — Hủy lần chạy đang chờ hoặc đang chạy.

### 3.6. Dashboard & Analytics Reports
- `GET /api/projects/{projectId}/dashboard` — Tổng số test case, tổng số run, passed/failed, pass rate, avg execution time, phân bố theo `testType`, và 5 lần chạy gần nhất.
- `GET /api/projects/{projectId}/reports` — Báo cáo tổng hợp project: overall pass rate, avg duration, **P95 & P99 latency**, **Error Category Distribution**, **Endpoint Failure Ranking** (endpoint nào nhiều lỗi nhất).
- `GET /api/test-runs/{id}/report` — Báo cáo chi tiết một đợt chạy: P95/P99 latency, status distribution, error categorization, endpoint failure stats, và danh sách `failedTestCases`.

---

## 4. Sample API (`sample-api/`)

- [UserApiController.java](file:///c:/Users/Administrator/Downloads/doantotnghiep/do-an-d22/sample-api/src/main/java/com/platform/sampleapi/controller/UserApiController.java): API CRUD User chuẩn tại `/api/v1/users`.
- [DemoBuggyStoreController.java](file:///c:/Users/Administrator/Downloads/doantotnghiep/do-an-d22/sample-api/src/main/java/com/platform/sampleapi/controller/DemoBuggyStoreController.java): Cài sẵn 5 lỗi thực nghiệm phục vụ demo:
  1. `POST /api/v1/products`: Thiếu validate `@Min`/`required` -> nhận giá âm/null và trả 201 thay vì 400.
  2. `POST /api/v1/orders`: Thiếu `@Valid`/null-check cho `customerEmail` & `quantity` -> gây `NullPointerException` (HTTP 500) khi gửi thiếu trường bắt buộc.
  3. `GET /api/v1/products/{id}`: Trả sai schema (`productTitle` thay vì `name`, `price` dạng String thay vì Number).
  4. `DELETE /api/v1/products/{id}`: Trả 200 OK ngay cả khi ID không tồn tại thay vì 404.
  5. `GET /api/v1/orders/admin`: Khai báo `@SecurityRequirement(name = "bearerAuth")` trong OpenAPI nhưng không kiểm tra `Authorization` header.

---

## 5. Frontend (`frontend/`)

- **Pages đã triển khai**:
  - `LoginPage.tsx`, `RegisterPage.tsx`
  - `ProjectsPage.tsx` (Card layout, tìm kiếm, tạo/sửa/xóa project)
  - `DashboardPage.tsx` (KPI cards, thanh Pass/Fail distribution, Test Type distribution, Recent Runs)
  - `EnvironmentsPage.tsx` (Quản lý môi trường + biến môi trường + nút Reveal/Hide Secrets)
  - `TestSuitesPage.tsx` (Quản lý suite, gán/gỡ test case, nút Run Suite)
  - `TestCasesPage.tsx` (Quản lý Test Cases + OpenAPI Explorer tab xem cây spec & operations)
  - `TestRunsPage.tsx` (Lịch sử chạy, lọc theo trạng thái, Rerun, Cancel)
  - `TestRunDetailPage.tsx` (Auto-polling 2s khi đang chạy, progress bar, bảng kết quả, Modal xem Request/Response diff & từng Assertion pass/fail)
  - `ReportsPage.tsx` (Pass Rate, P95/P99 latency, Endpoint Failure Ranking, Failure Categorization, danh sách Failed Test Cases)

---

## 6. Kiểm thử & Cách chạy

### Chạy kiểm thử tự động
```bash
# 1. Toàn bộ Backend (40 tests: Service + Controller + MockMvc) & Worker (621 tests)
mvn test

# 2. Kiểm tra TypeScript & Production Build Frontend
cd frontend
npm install
npm run build
```

### Chạy hệ thống runtime
```bash
# 1. Khởi động PostgreSQL & RabbitMQ (cần Docker Desktop đang bật)
docker compose up -d postgres rabbitmq

# 2. Chạy Backend (:8080), Worker (:8081), Sample API (:8088)
mvn -pl backend spring-boot:run
mvn -pl worker spring-boot:run
mvn -pl sample-api spring-boot:run

# 3. Chạy Frontend (:3000)
cd frontend && npm run dev
```
