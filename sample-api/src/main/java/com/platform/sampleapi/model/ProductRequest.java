package com.platform.sampleapi.model;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ProductRequest {
    @Schema(description = "Product name", example = "Clean Architecture Book", requiredMode = Schema.RequiredMode.REQUIRED)
    private String name;

    @Schema(description = "Product unit price (must be >= 1)", minimum = "1", example = "25", requiredMode = Schema.RequiredMode.REQUIRED)
    private Double price;

    @Schema(description = "Stock quantity (must be >= 0)", minimum = "0", example = "100")
    private Integer stock;
}
