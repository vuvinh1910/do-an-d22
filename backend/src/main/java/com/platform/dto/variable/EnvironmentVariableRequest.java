package com.platform.dto.variable;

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
public class EnvironmentVariableRequest {
    @NotBlank(message = "Variable key is required")
    @Size(max = 255, message = "Key cannot exceed 255 characters")
    private String key;

    @NotBlank(message = "Variable value is required")
    private String value;

    @Builder.Default
    private Boolean isSecret = false;
}
