package com.platform.dto.ai;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AiRunAnalysisResponse {
    private UUID testRunId;
    private String modelUsed;
    private String overallSeverity; // HEALTHY, LOW, MEDIUM, HIGH, CRITICAL
    private String summary;
    private int totalTests;
    private int passedTests;
    private int failedTests;
    private List<Finding> findings;
    private Instant analyzedAt;

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class Finding {
        private String endpoint;
        private String issueType;
        private String severity;
        private String rootCause;
        private String recommendation;
    }
}
