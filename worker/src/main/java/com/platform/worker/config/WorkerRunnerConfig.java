package com.platform.worker.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.platform.worker.runner.WebClientHttpRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Lớp cấu hình Spring tạo Bean WebClientHttpRunner dùng chung trong Worker,
 * để tiêm (dependency injection) vào JobExecutionService khi gửi HTTP request.
 */
@Configuration
public class WorkerRunnerConfig {

    @Bean
    public WebClientHttpRunner webClientHttpRunner(ObjectMapper objectMapper) {
        return new WebClientHttpRunner(objectMapper);
    }
}
