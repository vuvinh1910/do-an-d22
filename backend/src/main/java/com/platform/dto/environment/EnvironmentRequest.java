package com.platform.dto.environment;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class EnvironmentRequest {
    @NotBlank(message = "Environment name is required")
    @Size(max = 100, message = "Environment name cannot exceed 100 characters")
    private String name;

    @NotBlank(message = "Base URL is required")
    @Pattern(regexp = "^(http|https)://.*$", message = "Base URL must start with http:// or https://")
    private String baseUrl;

    @Builder.Default
    private Boolean isDefault = false;

    @Builder.Default
    private Boolean isActive = true;
}
