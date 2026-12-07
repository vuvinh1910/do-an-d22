package com.platform.testgenerator;

import com.platform.openapi.ApiOperationRepository;
import com.platform.openapi.ApiSpec;
import com.platform.openapi.ApiSpecRepository;
import com.platform.openapi.OpenApiImportService;
import com.platform.openapi.OpenApiParserService;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class NagerDateDemoTest {
    @Test
    void generatesValidTestFromNagerOpenApi() throws IOException {
        String filename = "nager-openapi.json";
        String rawContent;
        try (var input = Objects.requireNonNull(getClass().getResourceAsStream("/" + filename),
                "Dat nager-openapi.json vao backend/src/test/resources")) {
            rawContent = new String(input.readAllBytes(), StandardCharsets.UTF_8);
        }

        var specs = mock(ApiSpecRepository.class);
        var operations = mock(ApiOperationRepository.class);
        var cases = mock(TestCaseRepository.class);
        when(specs.save(any(ApiSpec.class))).thenAnswer(call -> call.getArgument(0));
        when(operations.saveAll(any())).thenAnswer(call -> call.getArgument(0));
        when(cases.save(any(TestCaseEntity.class))).thenAnswer(call -> call.getArgument(0));

        var importer = new OpenApiImportService(new OpenApiParserService(), specs, operations);
        var imported = importer.importSpec(UUID.randomUUID(), filename, rawContent);
        var operation = imported.operations().stream()
                .filter(op -> op.getMethod().equals("GET") && op.getPath().equals("/api/v4/Countries/Available"))
                .findFirst().orElseThrow();

        UUID operationId = UUID.randomUUID();
        when(operations.findById(operationId)).thenReturn(Optional.of(operation));
        var testCase = new TestGeneratorService(operations, cases).generateValid(operationId, null, 0);

        int expectedStatus = testCase.assertions().at("/0/expected").asInt();
        assertEquals(TestType.VALID, testCase.testType());
        assertEquals(200, expectedStatus);
        System.out.printf("Da doc %d endpoint%n", imported.operations().size());
        System.out.printf("%s | %s %s | Mong doi HTTP %d%n",
                testCase.testType(), operation.getMethod(), operation.getPath(), expectedStatus);
    }
}