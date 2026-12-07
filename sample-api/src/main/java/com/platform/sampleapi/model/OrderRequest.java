package com.platform.sampleapi.model;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.UUID;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class OrderRequest {
    @Schema(description = "Product ID", requiredMode = Schema.RequiredMode.REQUIRED)
    private UUID productId;

    @Schema(description = "Customer email", example = "buyer@example.com", requiredMode = Schema.RequiredMode.REQUIRED)
    private String customerEmail;

    @Schema(description = "Quantity (>= 1)", minimum = "1", example = "2", requiredMode = Schema.RequiredMode.REQUIRED)
    private Integer quantity;
}
