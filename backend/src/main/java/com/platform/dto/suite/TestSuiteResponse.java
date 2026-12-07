package com.platform.dto.suite;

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
public class TestSuiteResponse {
    private UUID id;
    private UUID projectId;
    private String name;
    private String description;
    private int testCaseCount;
    private Instant createdAt;
    private Instant updatedAt;
}
