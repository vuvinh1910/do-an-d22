package com.platform.dto.explorer;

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
public class ApiOperationDto {
    private UUID id;
    private UUID specId;
    private String method;
    private String path;
    private String operationId;
    private String summary;
    private JsonNode parameters;
    private JsonNode requestSchema;
    private JsonNode responsesSchema;
    private JsonNode security;
    private Instant createdAt;
}
