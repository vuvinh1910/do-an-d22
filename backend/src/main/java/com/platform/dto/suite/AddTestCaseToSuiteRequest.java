package com.platform.dto.suite;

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
public class AddTestCaseToSuiteRequest {
    @NotNull(message = "TestCase ID is required")
    private UUID testCaseId;

    @Builder.Default
    private Integer orderIndex = 0;
}
