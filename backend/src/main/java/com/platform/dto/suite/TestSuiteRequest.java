package com.platform.dto.suite;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class TestSuiteRequest {
    @NotBlank(message = "Suite name is required")
    @Size(max = 255, message = "Suite name cannot exceed 255 characters")
    private String name;

    private String description;
}
