package com.platform.dto.ai;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class GenerateAiSuggestionsRequest {
    private String promptContext;
    @Builder.Default
    private Integer maxSuggestions = 4;
}
