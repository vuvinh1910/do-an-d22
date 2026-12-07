package com.platform.dto.testrun;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.util.UUID;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class TestRunResponse {
    private UUID id;
    private UUID projectId;
    private String projectName;
    private UUID environmentId;
    private String environmentName;
    private UUID suiteId;
    private String suiteName;
    private String status; // QUEUED, RUNNING, COMPLETED, FAILED, CANCELLED
    private Integer totalTests;
    private Integer passedTests;
    private Integer failedTests;
    private Integer skippedTests;
    private Double passRate;
    private Instant startedAt;
    private Instant finishedAt;
    private Long durationMs;
    private Instant createdAt;
}
