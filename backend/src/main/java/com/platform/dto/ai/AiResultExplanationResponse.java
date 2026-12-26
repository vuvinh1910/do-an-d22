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
public class AiResultExplanationResponse {
    private UUID testResultId;
    private UUID testRunId;
    private String testCaseName;
    private String testType;
    private String endpoint;
    private String status; // PASSED, FAILED, ERROR, SKIPPED
    private String severity; // HEALTHY, MEDIUM, HIGH, CRITICAL
    private String issueType;
    private String plainSummary;
    private String whatWasTested;
    private String rootCause;
    private String recommendation;
    private List<String> assertionExplanations;
    private String modelUsed;
    private Instant analyzedAt;
}
