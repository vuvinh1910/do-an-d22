package com.platform.dto.report;

import com.platform.dto.testrun.TestRunResponse;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;
import java.util.Map;
import java.util.UUID;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ProjectReportResponse {
    private UUID projectId;
    private String projectName;
    private long totalRuns;
    private long totalTestsExecuted;
    private long totalPassed;
    private long totalFailed;
    private double overallPassRate;
    private double averageDurationMs;
    private long p95ResponseTimeMs;
    private long p99ResponseTimeMs;
    private Map<String, Long> errorCategoryDistribution;
    private List<EndpointFailureStat> endpointFailureStats;
    private List<TestRunResponse> recentRuns;
}
