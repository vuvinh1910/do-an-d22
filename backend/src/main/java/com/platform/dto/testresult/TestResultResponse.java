package com.platform.dto.testresult;

import com.fasterxml.jackson.databind.JsonNode;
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
public class TestResultResponse {
    private UUID id;
    private UUID testRunId;
    private UUID testCaseId;
    private String testCaseName;
    private String testType;
    private String status; // PASSED, FAILED, ERROR, SKIPPED
    private Integer httpStatus;
    private Long responseTimeMs;
    private JsonNode requestSent;
    private JsonNode responseReceived;
    private JsonNode assertionDetails;
    private String errorMessage;
    private Instant createdAt;
}
