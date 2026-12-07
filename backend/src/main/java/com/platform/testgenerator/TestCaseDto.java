package com.platform.testgenerator;

import com.fasterxml.jackson.databind.JsonNode;

import java.util.UUID;

public record TestCaseDto(UUID id, String operationId, String name, TestType testType, int orderIndex,
                          JsonNode request, JsonNode assertions, JsonNode extractions) {
}
