package com.platform.dto.dashboard;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;
import java.util.Map;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class DashboardMetricsResponse {
    private long totalTestCases;
    private long totalRuns;
    private long passedTests;
    private long failedTests;
    private double passRate;
    private double averageExecutionTime;
    private List<RecentRunDto> recentRuns;
    private Map<String, Long> testTypeDistribution;
}
