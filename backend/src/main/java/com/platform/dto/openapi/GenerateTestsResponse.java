package com.platform.dto.openapi;

import com.platform.dto.testcase.TestCaseDto;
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
public class GenerateTestsResponse {
    private UUID suiteId;
    private String suiteName;
    private int generatedCount;
    private List<TestCaseDto> testCases;
    private List<String> skippedOperations;
}
