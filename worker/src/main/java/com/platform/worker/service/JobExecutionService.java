package com.platform.worker.service;

import com.platform.worker.model.HttpResponseData;
import com.platform.worker.model.ResolvedHttpRequest;
import com.platform.worker.model.TestExecutionJob;
import com.platform.worker.persistence.TestResultStore;
import com.platform.worker.runner.RetryingHttpRunner;
import com.platform.worker.runner.WebClientHttpRunner;
import com.platform.worker.runtime.SequentialExecution;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.function.BiFunction;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Dịch vụ điều phối chính cho một lần chạy kiểm thử (TestExecutionJob).
 * Áp dụng cơ chế streaming: cứ chạy xong bước nào thì lưu ngay kết quả bước đó xuống PostgreSQL
 * để giao diện cập nhật tiến độ kịp thời và không mất dữ liệu các bước trước nếu bị gián đoạn giữa chừng.
 */
@Service
public class JobExecutionService {
    private final BiFunction<ResolvedHttpRequest, Duration, Mono<HttpResponseData>> runner;
    private final SequentialExecution customExecution;
    private final TestResultStore resultStore;

    @Autowired
    public JobExecutionService(WebClientHttpRunner runner, TestResultStore resultStore) {
        this(Objects.requireNonNull(runner, "WebClientHttpRunner is required")::execute, resultStore);
    }

    public JobExecutionService(BiFunction<ResolvedHttpRequest, Duration, Mono<HttpResponseData>> runner, TestResultStore resultStore) {
        this.runner = Objects.requireNonNull(runner, "HTTP runner is required");
        this.resultStore = Objects.requireNonNull(resultStore, "TestResultStore is required");
        this.customExecution = null;
    }

    JobExecutionService(SequentialExecution execution, TestResultStore resultStore) {
        this.runner = null;
        this.customExecution = Objects.requireNonNull(execution, "SequentialExecution is required");
        this.resultStore = Objects.requireNonNull(resultStore, "TestResultStore is required");
    }

    /**
     * Thực thi trọn bộ các Test Case trong một TestExecutionJob và trả về danh sách ID các TestResult đã lưu.
     */
    public List<UUID> executeJob(TestExecutionJob job) {
        if (job == null) {
            throw new IllegalArgumentException("TestExecutionJob is required");
        }

        // Lập bảng tra cứu nhanh metadata (tên, loại test) theo ID của từng Test Case
        Map<String, TestExecutionJob.JobTestCase> testCasesById = job.testCases().stream()
                .collect(Collectors.toMap(tc -> tc.id().toString(), Function.identity()));

        Duration timeout = Duration.ofMillis(job.settings().timeoutMs());
        List<SequentialExecution.Step> steps = job.toSteps();

        // Bọc WebClientHttpRunner bên trong RetryingHttpRunner để tự thử lại các phương thức lũy đẳng khi gặp lỗi mạng
        SequentialExecution executor = customExecution != null
                ? customExecution
                : new SequentialExecution(new RetryingHttpRunner(runner, job.settings().maxRetries()));

        // Chạy tuần tự dạng streaming; dùng publishOn(Schedulers.boundedElastic()) để đẩy thao tác lưu JPA (blocking)
        // sang nhóm luồng riêng, tuyệt đối không làm nghẽn vòng lặp sự kiện non-blocking của Reactor Netty.
        List<UUID> savedResultIds = executor.executeStream(
                job.environment().baseUrl(),
                job.environment().variables(),
                steps,
                timeout,
                job.settings().stopOnFirstFailure()
        ).publishOn(Schedulers.boundedElastic())
         .map(stepResult -> {
            var testCase = testCasesById.get(stepResult.stepId());
            if (testCase == null) {
                throw new IllegalStateException("Step result id not found in job: " + stepResult.stepId());
            }
            // Che thông tin nhạy cảm ([REDACTED]) và lưu ngay bản ghi kết quả của bước này vào PostgreSQL
            return resultStore.save(
                    job.testRunId(),
                    testCase.id(),
                    testCase.name(),
                    testCase.testType(),
                    stepResult
            );
        }).collectList().block();

        return savedResultIds == null ? List.of() : List.copyOf(savedResultIds);
    }
}
