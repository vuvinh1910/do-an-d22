package com.platform.worker.consumer;

import com.platform.worker.model.TestExecutionJob;
import com.platform.worker.service.JobExecutionService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.AmqpRejectAndDontRequeueException;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Objects;
import java.util.UUID;

/**
 * Bộ lắng nghe (Consumer) nhận gói công việc kiểm thử TestExecutionJob từ hàng đợi RabbitMQ.
 * Đây là điểm vào đầu tiên của Worker khi người dùng bấm "Run Test" trên giao diện web.
 */
@Component
public class JobConsumer {
    private static final Logger log = LoggerFactory.getLogger(JobConsumer.class);

    private final JobExecutionService jobExecutionService;

    public JobConsumer(JobExecutionService jobExecutionService) {
        this.jobExecutionService = Objects.requireNonNull(jobExecutionService, "JobExecutionService is required");
    }

    /**
     * Lắng nghe hàng đợi test.execution.queue (chạy song song theo cấu hình concurrency 2..5, prefetch 1 trong application.yml).
     * Phân loại rõ 2 nhóm lỗi:
     * - Gói tin rỗng hoặc sai cấu trúc không thể tự phục hồi -> ném AmqpRejectAndDontRequeueException
     *   để RabbitMQ đẩy thẳng sang Dead-Letter Queue (test.execution.dlq), tránh lặp vô hạn làm kẹt hàng đợi.
     * - Lỗi tạm thời (VD: mất kết nối DB thoáng qua) -> ném lại ngoại lệ để RabbitMQ xử lý retry.
     */
    @RabbitListener(queues = "${app.rabbitmq.queue.execution:test.execution.queue}")
    public void handleTestExecutionJob(TestExecutionJob job) {
        if (job == null) {
            log.error("Received null TestExecutionJob payload");
            // Từ chối vĩnh viễn và không đưa lại queue chính -> tự động chuyển sang DLQ
            throw new AmqpRejectAndDontRequeueException("Payload is null");
        }

        try {
            log.info("Received TestExecutionJob: jobId={}, testRunId={}, caseCount={}",
                    job.jobId(), job.testRunId(), job.testCases().size());
            // Giao toàn bộ bộ Test Case cho JobExecutionService thực thi và lưu kết quả từng bước
            List<UUID> resultIds = jobExecutionService.executeJob(job);
            log.info("Completed TestExecutionJob: jobId={}, savedResults={}", job.jobId(), resultIds.size());
        } catch (IllegalArgumentException | IllegalStateException e) {
            log.error("Invalid job payload or unrecoverable state: {}", e.getMessage());
            // Lỗi dữ liệu hỏng (poison message): đẩy sang DLQ để Backend đánh dấu TestRun là FAILED
            throw new AmqpRejectAndDontRequeueException("Invalid job payload: " + e.getMessage(), e);
        } catch (Exception e) {
            log.error("Transient error executing job: {}", e.getMessage(), e);
            throw e;
        }
    }
}
