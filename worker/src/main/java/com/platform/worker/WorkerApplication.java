package com.platform.worker;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * Điểm khởi chạy chính của dịch vụ Execution Worker (Spring Boot).
 * Dịch vụ này chạy độc lập trên cổng 8081, chuyên nhận TestExecutionJob từ RabbitMQ,
 * gửi HTTP request tới API cần kiểm thử, chấm 5 loại Assertion và lưu kết quả vào PostgreSQL.
 */
@SpringBootApplication
public class WorkerApplication {

    public static void main(String[] args) {
        SpringApplication.run(WorkerApplication.class, args);
    }
}
