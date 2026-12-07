package com.platform.dto.testrun;

import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.UUID;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class TestRunCreateRequest {
    @NotNull(message = "Project ID is required")
    private UUID projectId;

    @NotNull(message = "Suite ID is required")
    private UUID suiteId;

    @NotNull(message = "Environment ID is required")
    private UUID environmentId;

    @Builder.Default
    private Long timeoutMs = 10000L;

    @Builder.Default
    private Integer maxRetries = 0;

    @Builder.Default
    private Integer concurrency = 1;

    @Builder.Default
    private Boolean stopOnFirstFailure = false;
}
