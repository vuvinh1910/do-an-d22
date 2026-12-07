package com.platform.dto.openapi;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.UUID;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class GenerateTestsRequest {
    private UUID suiteId;
    private String newSuiteName;
    private Integer firstOrderIndex;
}
