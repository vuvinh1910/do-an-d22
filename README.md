# OpenAPI Automated Testing Platform

Nền tảng web tự động sinh và thực thi kịch bản kiểm thử REST API dựa trên đặc tả OpenAPI (Swagger / OpenAPI 3.0 & 3.1), tích hợp RabbitMQ Worker, API Chaining, Báo cáo phân tích lỗi và Trợ lý AI đề xuất Test Case / phân tích nguyên nhân lỗi.

---

## 🏗️ Cấu trúc dự án

```text
openapi-testing-platform/
│
├── frontend/             # Giao diện React 18 + TypeScript + Vite + Nginx reverse proxy
├── backend/              # Spring Boot 3 (Auth, Project & Members, OpenAPI Parser, Test Generator, Chaining, Test Run, Dashboard, Reports, AI Assistant)
├── worker/               # Test Execution Worker (RabbitMQ consumer, WebClient HTTP runner, Assertion Engine, Chaining runtime, Sensitive-only redaction)
├── sample-api/           # API mẫu (Spring Boot + SpringDoc /v3/api-docs) cài sẵn 5 bug để demo kiểm thử thực nghiệm
│
├── docs/                 # Tài liệu kỹ thuật, ERD, DB Schema & API Contracts
├── docker-compose.yml    # Khởi chạy trọn bộ 6 containers (Postgres, RabbitMQ, Sample API, Backend, Worker, Frontend)
├── pom.xml               # Maven multi-module (Java 21)
├── README.md
└── AGENTS.md
```

---

## 🚀 Chạy trọn bộ hệ thống chỉ với 1 lệnh (Docker Compose)

Yêu cầu máy đã cài **Docker Desktop** (không cần cài Maven hay Node.js trên máy host).

```bash
# Build & khởi chạy toàn bộ 6 containers
docker compose up --build -d

# Kiểm tra trạng thái healthy của tất cả containers
docker compose ps
```

### Địa chỉ truy cập các dịch vụ:
* **Web UI (Frontend)**: [http://localhost:3000](http://localhost:3000)
* **Backend API**: [http://localhost:8080](http://localhost:8080) (Healthcheck: `GET /api/health`)
* **Sample Target API (Swagger UI)**: [http://localhost:8088/swagger-ui.html](http://localhost:8088/swagger-ui.html) | OpenAPI JSON: [http://localhost:8088/v3/api-docs](http://localhost:8088/v3/api-docs)
* **RabbitMQ Management UI**: [http://localhost:15672](http://localhost:15672) (`rabbitmq` / `rabbitmqpassword`)
* **PostgreSQL 16**: `localhost:5432` | DB: `openapi_testing_db` (`postgres` / `postgrespassword`)

### Cấu hình LLM API thật cho tính năng AI (Tùy chọn)
Mặc định hệ thống có bộ phân tích OpenAPI & nguyên nhân lỗi tích hợp sẵn (`heuristic-openapi-analyzer-v1`) để chạy ổn định kể cả khi không có API key. Nếu muốn kết nối LLM thật (OpenAI / Gemini OpenAI-compatible):

```bash
# Ví dụ đặt biến môi trường trước khi chạy docker compose up -d
AI_API_URL=https://api.openai.com/v1/chat/completions
AI_API_KEY=<your-api-key>
AI_MODEL=gpt-4o-mini
```

---

## 🎯 Kịch bản Demo nhanh cho buổi Bảo vệ Đồ án

1. Mở [http://localhost:3000](http://localhost:3000), đăng ký tài khoản mới và tạo một Project.
2. Trong sidebar trái, mở **Project Members** để thêm thành viên theo email và phân quyền (`ADMIN` / `MEMBER` / `VIEWER`).
3. Vào **Environments** $\rightarrow$ tạo Environment `Sample API Docker` với Base URL `http://sample-api:8088` (đặt Default), thêm biến bí mật `auth_token` (`Secret = true` $\rightarrow$ hiển thị ẩn `********`).
4. Vào **API Specs** $\rightarrow$ bấm **Import Sample API Spec** (hoặc tải file từ `http://localhost:8088/v3/api-docs`) $\rightarrow$ bấm **Generate All Tests** để tự động sinh đầy đủ 6 loại test case (`VALID`, `BOUNDARY`, `NEGATIVE`, `MISSING_REQUIRED`, `TYPE_ERROR`, `AUTH`) vào một Test Suite.
5. Vào **Test Suites** $\rightarrow$ có thể bấm **Chain Steps** để trích xuất biến từ response bước trước (`$.id`) truyền vào bước sau (`{{createdId}}`) $\rightarrow$ bấm **RUN TEST** để đẩy job qua RabbitMQ cho Worker thực thi song song.
6. Vào **Test Run Detail** để xem tiến độ cập nhật tự động, nhấn từng dòng kết quả để mở **Request/Response Diff** & chi tiết Assertion (`Authorization` header tự động `[REDACTED]`).
7. Vào **AI Assistant** $\rightarrow$ chọn endpoint $\rightarrow$ bấm **Generate AI Suggestions** $\rightarrow$ duyệt (**Approve**) để thêm vào Test Suite hoặc từ chối (**Reject**).
8. Vào **Reports** $\rightarrow$ xem P95/P99 latency, bảng xếp hạng endpoint nhiều lỗi nhất, phân loại lỗi, và bấm **AI Root-Cause Analysis** để AI chẩn đoán 5 bug cài sẵn trong `sample-api`.
9. Vào **Dashboard** để xem tổng quan chỉ số dự án.

---

## 🧪 Chạy bộ kiểm thử tự động (Unit & Integration Tests)

```bash
# Chạy toàn bộ 700+ unit & integration tests cho backend, worker, sample-api bằng Docker Maven
docker run --rm -v "${PWD}:/workspace" -v maven_repo_cache:/root/.m2 -w /workspace maven:3.9.9-eclipse-temurin-21-alpine mvn test -B

# Build & kiểm tra TypeScript Frontend
docker run --rm -v "${PWD}/frontend:/app" -w /app node:20-alpine sh -c "npm install && npm run build"
```

---

## 👥 Phân chia trách nhiệm

Chi tiết tại: [tasks-division.md](docs/development/tasks-division.md)

* **Người 1 — OpenAPI & Test Generator**: Parse OpenAPI 3.0/3.1 (JSON/YAML), sinh test case (`VALID`, `BOUNDARY`, `NEGATIVE`, `MISSING_REQUIRED`, `TYPE_ERROR`, `AUTH`), API Chaining.
* **Người 2 — Execution Engine & Worker**: RabbitMQ Consumer + DLX/DLQ, WebClient HTTP Runner + Retry, Assertion Engine (`STATUS_CODE`, `JSON_SCHEMA`, `JSON_PATH`, `RESPONSE_TIME`, `HEADER`), Runtime Variable Chaining & Redaction.
* **Người 3 — Platform Backend, AI & Web UI**: Auth JWT, Project/Members, Environment/Secrets, Test Suite/Run, Dashboard & Reports, AI Suggestions/Analysis, React + TypeScript UI.
