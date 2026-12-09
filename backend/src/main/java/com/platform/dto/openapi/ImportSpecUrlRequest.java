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
public class ImportSpecUrlRequest {
    @NotBlank(message = "OpenAPI spec URL is required")
    private String url;
}
