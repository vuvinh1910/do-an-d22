package com.platform.dto.testcase;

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
public class TestCaseDto {
    private UUID id;
    private UUID projectId;
    private UUID suiteId;
    private UUID operationId;
    private String name;
    private String testType;
    private JsonNode requestTemplate;
    private JsonNode assertionRules;
    private JsonNode extractionRules;
    private Integer orderIndex;
    private Boolean isActive;
    private Instant createdAt;
    private Instant updatedAt;
}
