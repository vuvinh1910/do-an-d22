package com.platform.dto.ai;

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
public class AiSuggestionResponse {
    private UUID id;
    private UUID projectId;
    private UUID operationId;
    private String operationMethod;
    private String operationPath;
    private String modelName;
    private String promptContext;
    private String rationale;
    private JsonNode suggestedCase;
    private String status;
    private UUID reviewedBy;
    private Instant reviewedAt;
    private Instant createdAt;
}
