package com.platform.testgenerator;

import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import com.platform.testgenerator.TestCaseChainService.Extraction;
import com.platform.testgenerator.TestCaseChainService.Step;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class TestCaseChainServiceTest {
    private static final JsonNodeFactory NODES = JsonNodeFactory.instance;

    @Test
    void connectsBodyAndHeaderExtractionsToLaterRequestFields() {
        var cases = mock(TestCaseRepository.class);
        UUID create = UUID.randomUUID();
        UUID read = UUID.randomUUID();
        var createCase = testCase("POST", "/users");
        var readCase = testCase("GET", "/users/{id}");
        when(cases.findById(create)).thenReturn(Optional.of(createCase));
        when(cases.findById(read)).thenReturn(Optional.of(readCase));
        var service = new TestCaseChainService(cases);

        var result = service.configure(List.of(
                new Step(create, List.of(new Extraction("userId", "BODY", "$.ids[0]", null),
                        new Extraction("token", "HEADER", null, "X-Session")), Map.of()),
                new Step(read, List.of(), Map.of("/pathParams/id", "userId", "/headers/Authorization", "token"))), 10);

        assertThat(result).extracting(TestCaseDto::orderIndex).containsExactly(10, 11);
        assertThat(result.getFirst().extractions().at("/0/variableName").asText()).isEqualTo("userId");
        assertThat(result.getFirst().extractions().at("/1/headerName").asText()).isEqualTo("X-Session");
        assertThat(readCase.toDto().request().at("/pathParams/id").asText()).isEqualTo("{{userId}}");
        assertThat(readCase.toDto().request().at("/headers/Authorization").asText()).isEqualTo("{{token}}");
    }

    @Test
    void rejectsMissingDependenciesBeforeChangingAnyStep() {
        var cases = mock(TestCaseRepository.class);
        UUID create = UUID.randomUUID();
        UUID read = UUID.randomUUID();
        var createCase = testCase("POST", "/users");
        var readCase = testCase("GET", "/users/{id}");
        when(cases.findById(create)).thenReturn(Optional.of(createCase));
        when(cases.findById(read)).thenReturn(Optional.of(readCase));
        var service = new TestCaseChainService(cases);

        assertThatThrownBy(() -> service.configure(List.of(
                new Step(create, List.of(new Extraction("userId", "BODY", "$.id", null)), Map.of()),
                new Step(read, List.of(), Map.of("/pathParams/id", "missing"))), 5))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("No earlier step");
        assertThat(createCase.toDto().orderIndex()).isZero();
        assertThat(createCase.toDto().extractions()).isEmpty();
        assertThat(readCase.toDto().request().at("/pathParams/id").asText()).isEqualTo("original");
        assertThatThrownBy(() -> new Extraction("id", "BODY", "$.ids[*]", null))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("definite JSONPath");
    }

    private TestCaseEntity testCase(String method, String path) {
        var request = NODES.objectNode().put("method", method).put("path", path);
        request.putObject("headers").put("Authorization", "original");
        request.putObject("pathParams").put("id", "original");
        request.putObject("queryParams");
        return new TestCaseEntity(null, null, method + " " + path, TestType.VALID, 0, request,
                NODES.arrayNode(), NODES.arrayNode());
    }
}
