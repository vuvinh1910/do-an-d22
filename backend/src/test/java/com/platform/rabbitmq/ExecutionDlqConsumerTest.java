package com.platform.rabbitmq;

import com.platform.entity.TestRunEntity;
import com.platform.rabbitmq.model.JobPayload;
import com.platform.repository.TestRunRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ExecutionDlqConsumerTest {

    @Mock
    private TestRunRepository testRunRepository;

    private ExecutionDlqConsumer dlqConsumer;

    @BeforeEach
    void setUp() {
        dlqConsumer = new ExecutionDlqConsumer(testRunRepository);
    }

    @Test
    void handleDeadLetterJob_marksRunningTestRunAsFailed() {
        UUID runId = UUID.randomUUID();
        TestRunEntity run = TestRunEntity.builder()
                .id(runId)
                .status("RUNNING")
                .startedAt(Instant.now().minusSeconds(2))
                .build();
        when(testRunRepository.findById(runId)).thenReturn(Optional.of(run));

        JobPayload payload = JobPayload.builder()
                .jobId(UUID.randomUUID())
                .testRunId(runId)
                .build();

        dlqConsumer.handleDeadLetterJob(payload);

        assertEquals("FAILED", run.getStatus());
        assertNotNull(run.getFinishedAt());
        assertTrue(run.getDurationMs() >= 1L);
        verify(testRunRepository).save(run);
    }

    @Test
    void handleDeadLetterJob_ignoresAlreadyCompletedRun() {
        UUID runId = UUID.randomUUID();
        TestRunEntity run = TestRunEntity.builder()
                .id(runId)
                .status("COMPLETED")
                .build();
        when(testRunRepository.findById(runId)).thenReturn(Optional.of(run));

        dlqConsumer.handleDeadLetterJob(JobPayload.builder().testRunId(runId).build());

        assertEquals("COMPLETED", run.getStatus());
        verify(testRunRepository, never()).save(any());
    }

    @Test
    void handleDeadLetterJob_ignoresNullOrMissingRunId() {
        dlqConsumer.handleDeadLetterJob(null);
        dlqConsumer.handleDeadLetterJob(JobPayload.builder().jobId(UUID.randomUUID()).build());
        verify(testRunRepository, never()).findById(any());
    }

    @Test
    void dlqListenerMethodReturnsVoid() throws NoSuchMethodException {
        var method = ExecutionDlqConsumer.class.getMethod("handleDeadLetterJob", JobPayload.class);
        assertEquals(void.class, method.getReturnType());
    }
}
