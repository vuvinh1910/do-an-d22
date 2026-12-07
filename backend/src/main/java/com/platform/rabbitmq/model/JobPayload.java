package com.platform.rabbitmq.model;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.databind.JsonNode;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;
import java.util.Map;
import java.util.UUID;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@JsonInclude(JsonInclude.Include.NON_NULL)
public class JobPayload {
    private UUID jobId;
    private UUID testRunId;
    private UUID projectId;
    private EnvironmentPayload environment;
    private SettingsPayload settings;
    private List<TestCasePayload> testCases;

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public static class EnvironmentPayload {
        private UUID id;
        private String name;
        private String baseUrl;
        private Map<String, Object> variables;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public static class SettingsPayload {
        private long timeoutMs;
        private int maxRetries;
        private int concurrency;
        private boolean stopOnFirstFailure;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public static class TestCasePayload {
        private UUID id;
        private String operationId;
        private String name;
        private String testType;
        private int orderIndex;
        private RequestPayload request;
        private List<JsonNode> assertions;
        private List<JsonNode> extractions;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public static class RequestPayload {
        private String method;
        private String path;
        private Map<String, Object> headers;
        private Map<String, Object> pathParams;
        private Map<String, Object> queryParams;
        private Object body;
    }
}
