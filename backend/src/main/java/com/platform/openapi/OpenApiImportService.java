package com.platform.openapi;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.UUID;

@Service
public class OpenApiImportService {
    private final OpenApiParserService parser;
    private final ApiSpecRepository specs;
    private final ApiOperationRepository operations;

    public OpenApiImportService(OpenApiParserService parser, ApiSpecRepository specs,
                                ApiOperationRepository operations) {
        this.parser = parser;
        this.specs = specs;
        this.operations = operations;
    }

    @Transactional
    public ImportResult importSpec(UUID projectId, String filename, String rawContent) {
        Objects.requireNonNull(projectId, "projectId");
        SpecFormat format = formatOf(filename);
        var parsed = parser.parse(rawContent, format);
        ApiSpec spec = specs.save(new ApiSpec(projectId, parsed.title(), parsed.version(), rawContent, format));
        List<ApiOperation> endpoints = parsed.endpoints().stream()
                .map(endpoint -> new ApiOperation(spec, endpoint))
                .toList();
        return new ImportResult(spec, List.copyOf(operations.saveAll(endpoints)));
    }

    private SpecFormat formatOf(String filename) {
        String name = filename == null ? "" : filename.toLowerCase(Locale.ROOT);
        if (name.endsWith(".json")) {
            return SpecFormat.JSON;
        }
        if (name.endsWith(".yaml") || name.endsWith(".yml")) {
            return SpecFormat.YAML;
        }
        throw new InvalidOpenApiException("File extension must be .json, .yaml, or .yml");
    }

    public record ImportResult(ApiSpec spec, List<ApiOperation> operations) {
    }
}
