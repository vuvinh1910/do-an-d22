package com.platform.rabbitmq;

import com.platform.entity.TestRunEntity;
import com.platform.rabbitmq.model.JobPayload;
import com.platform.repository.TestRunRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

/**
 * Listens to the execution Dead Letter Queue (test.execution.dlq) so that
 * any job rejected as a poison pill by the Worker transitions its TestRun
 * from QUEUED/RUNNING to FAILED instead of staying stuck in RUNNING forever.
 */
@Component
public class ExecutionDlqConsumer {

    private static final Logger log = LoggerFactory.getLogger(ExecutionDlqConsumer.class);

    private final TestRunRepository testRunRepository;

    public ExecutionDlqConsumer(TestRunRepository testRunRepository) {
        this.testRunRepository = testRunRepository;
    }

    @RabbitListener(queues = "${app.rabbitmq.queue.execution-dlq:test.execution.dlq}")
    @Transactional
    public void handleDeadLetterJob(JobPayload failedJob) {
        if (failedJob == null || failedJob.getTestRunId() == null) {
            log.warn("Received dead-lettered execution message without a valid testRunId; ignoring");
            return;
        }

        UUID runId = failedJob.getTestRunId();
        testRunRepository.findById(runId).ifPresentOrElse(run -> {
            if ("QUEUED".equals(run.getStatus()) || "RUNNING".equals(run.getStatus())) {
                markRunFailed(run);
                log.warn("Marked dead-lettered TestRun {} (jobId={}) as FAILED", runId, failedJob.getJobId());
            } else {
                log.info("Dead-lettered job received for already terminal TestRun {} (status={})",
                        runId, run.getStatus());
            }
        }, () -> log.warn("Dead-lettered job references unknown TestRun {}", runId));
    }

    private void markRunFailed(TestRunEntity run) {
        Instant now = Instant.now();
        run.setStatus("FAILED");
        if (run.getFinishedAt() == null) {
            run.setFinishedAt(now);
        }
        if (run.getStartedAt() != null && run.getFinishedAt() != null) {
            run.setDurationMs(Math.max(1L, Duration.between(run.getStartedAt(), run.getFinishedAt()).toMillis()));
        }
        testRunRepository.save(run);
    }
}
