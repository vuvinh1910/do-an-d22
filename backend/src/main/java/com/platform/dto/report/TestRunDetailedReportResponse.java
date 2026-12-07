package com.platform.dto.report;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class TestRunDetailedReportResponse {
    private UUID runId;
    private UUID projectId;
    private String projectName;
    private String environmentName;
    private String suiteName;
    private String status;
    private Instant startedAt;
    private Instant finishedAt;
    private long durationMs;
    private int total;
    private int passed;
    private int failed;
    private int skipped;
    private double passRate;
    private long p95ResponseTimeMs;
    private long p99ResponseTimeMs;
    private Map<String, Long> statusDistribution;
    private Map<String, Long> errorCategoryDistribution;
    private List<EndpointFailureStat> endpointFailureStats;
    private List<FailedTestCaseSummary> failedTestCases;
}
