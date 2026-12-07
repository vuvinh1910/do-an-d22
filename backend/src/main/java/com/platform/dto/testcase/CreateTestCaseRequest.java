package com.platform.dto.testcase;

import com.fasterxml.jackson.databind.JsonNode;
import jakarta.validation.constraints.NotBlank;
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
public class CreateTestCaseRequest {
    @NotBlank(message = "TestCase name is required")
    private String name;

    @NotBlank(message = "Test type is required")
    private String testType; // VALID, BOUNDARY, NEGATIVE, MISSING_REQUIRED, TYPE_ERROR, AUTH

    @NotNull(message = "Request template is required")
    private JsonNode requestTemplate;

    @NotNull(message = "Assertion rules are required")
    private JsonNode assertionRules;

    private JsonNode extractionRules;

    @Builder.Default
    private Integer orderIndex = 0;

    @Builder.Default
    private Boolean isActive = true;

    private UUID operationId;
    private UUID suiteId;
}
