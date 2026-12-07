package com.platform.dto.testresult;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;
import java.util.UUID;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class TestRunResultsResponse {
    private UUID runId;
    private String status;
    private int total;
    private int passed;
    private int failed;
    private int skipped;
    private double passRate;
    private long durationMs;
    private List<TestResultResponse> results;
}
