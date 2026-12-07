package com.platform.dto.dashboard;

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
public class RecentRunDto {
    private UUID id;
    private String suiteName;
    private String environmentName;
    private String status;
    private int total;
    private int passed;
    private int failed;
    private double passRate;
    private Instant createdAt;
}
