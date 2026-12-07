package com.platform.dto.report;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class EndpointFailureStat {
    private String endpoint;
    private String method;
    private String path;
    private long totalExecutions;
    private long failedCount;
    private double failureRate;
    private String commonError;
}
