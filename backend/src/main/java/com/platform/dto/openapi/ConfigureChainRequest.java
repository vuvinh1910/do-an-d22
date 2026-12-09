package com.platform.dto.openapi;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ConfigureChainRequest {
    private UUID suiteId;

    @Builder.Default
    private Integer firstOrderIndex = 1;

    @NotEmpty(message = "A test chain requires at least two steps")
    @Valid
    private List<StepRequest> steps;

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class StepRequest {
        @NotNull(message = "testCaseId is required")
        private UUID testCaseId;

        @Builder.Default
        private List<ExtractionRequest> extractions = Collections.emptyList();

        @Builder.Default
        private Map<String, String> bindings = Collections.emptyMap();
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class ExtractionRequest {
        private String variableName;
        private String source;
        private String jsonPath;
        private String headerName;
    }
}
