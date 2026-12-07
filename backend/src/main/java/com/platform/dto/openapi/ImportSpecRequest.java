package com.platform.dto.openapi;

import jakarta.validation.constraints.NotBlank;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ImportSpecRequest {
    @NotBlank(message = "Filename is required (must end with .json, .yaml, or .yml)")
    private String filename;

    @NotBlank(message = "OpenAPI content is required")
    private String content;
}
