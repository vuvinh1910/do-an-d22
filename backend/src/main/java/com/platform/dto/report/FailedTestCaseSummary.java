package com.platform.dto.report;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.UUID;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class FailedTestCaseSummary {
    private UUID testCaseId;
    private String name;
    private String testType;
    private Integer httpStatus;
    private Integer expectedStatus;
    private Long responseTimeMs;
    private String errorMessage;
    private String assertionFailure;
}
