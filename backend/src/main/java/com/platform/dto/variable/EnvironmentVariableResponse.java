package com.platform.dto.variable;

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
public class EnvironmentVariableResponse {
    private UUID id;
    private UUID environmentId;
    private String key;
    private String value;
    private Boolean isSecret;
    private Instant createdAt;
    private Instant updatedAt;
}
