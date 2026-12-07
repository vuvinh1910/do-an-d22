package com.platform.dto.explorer;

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
public class ApiSpecDto {
    private UUID id;
    private UUID projectId;
    private String title;
    private String version;
    private String format;
    private int operationCount;
    private Instant createdAt;
}
