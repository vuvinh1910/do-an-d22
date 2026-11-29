package com.platform.openapi;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.ArrayList;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class OpenApiImportServiceTest {
    @Mock
    private ApiSpecRepository specs;
    @Mock
    private ApiOperationRepository operations;

    @Test
    void savesOriginalContentAndOperationsUnderTheSameSpec() {
        String yaml = """
                openapi: 3.0.3
                info: {title: Users, version: 1.0.0}
                paths:
                  /users:
                    get:
                      responses:
                        '200': {description: OK}
                """;
        UUID projectId = UUID.randomUUID();
        when(specs.save(any(ApiSpec.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(operations.saveAll(any())).thenAnswer(invocation -> {
            Iterable<ApiOperation> entities = invocation.getArgument(0);
            var saved = new ArrayList<ApiOperation>();
            entities.forEach(saved::add);
            return saved;
        });
        var service = new OpenApiImportService(new OpenApiParserService(), specs, operations);

        var result = service.importSpec(projectId, "users.YML", yaml);

        assertThat(result.spec().getProjectId()).isEqualTo(projectId);
        assertThat(result.spec().getRawContent()).isEqualTo(yaml);
        assertThat(result.spec().getFormat()).isEqualTo(SpecFormat.YAML);
        assertThat(result.operations()).singleElement().satisfies(operation -> {
            assertThat(operation.getSpec()).isSameAs(result.spec());
            assertThat(operation.getPath()).isEqualTo("/users");
        });
    }

    @Test
    void neverPersistsAnInvalidDocumentOrFileFormat() {
        var service = new OpenApiImportService(new OpenApiParserService(), specs, operations);
        var projectId = UUID.randomUUID();

        assertThatThrownBy(() -> service.importSpec(projectId, "users.json", "{}"))
                .isInstanceOf(InvalidOpenApiException.class);
        assertThatThrownBy(() -> service.importSpec(projectId, "users.txt", "ignored"))
                .isInstanceOf(InvalidOpenApiException.class).hasMessageContaining("extension");
        verifyNoInteractions(specs, operations);
    }
}
