package com.platform.openapi;

import com.fasterxml.jackson.databind.JsonNode;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "api_operations")
public class ApiOperation {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "spec_id", nullable = false)
    private ApiSpec spec;

    @Column(nullable = false, length = 10)
    private String method;

    @Column(nullable = false, length = 500)
    private String path;

    @Column(name = "operation_id")
    private String operationId;

    @Column(columnDefinition = "text")
    private String summary;

    @JdbcTypeCode(SqlTypes.JSON)
    private JsonNode parameters;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "request_schema")
    private JsonNode requestSchema;

    @Column(name = "request_media_type", columnDefinition = "text")
    private String requestMediaType;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "responses_schema")
    private JsonNode responsesSchema;

    @JdbcTypeCode(SqlTypes.JSON)
    private JsonNode security;

    @CreationTimestamp
    @Column(name = "created_at", updatable = false)
    private Instant createdAt;

    protected ApiOperation() {
    }

    ApiOperation(ApiSpec spec, OpenApiParserService.Endpoint endpoint) {
        this.spec = spec;
        this.method = endpoint.method();
        this.path = endpoint.path();
        this.operationId = endpoint.operationId();
        this.summary = endpoint.summary();
        this.parameters = endpoint.parameters();
        this.requestSchema = endpoint.requestSchema();
        this.requestMediaType = endpoint.requestMediaType();
        this.responsesSchema = endpoint.responsesSchema();
        this.security = endpoint.security();
    }

    public UUID getId() {
        return id;
    }

    public ApiSpec getSpec() {
        return spec;
    }

    public String getMethod() {
        return method;
    }

    public String getPath() {
        return path;
    }

    public String getOperationId() {
        return operationId;
    }

    public String getSummary() {
        return summary;
    }

    public JsonNode getParameters() {
        return parameters;
    }

    public JsonNode getRequestSchema() {
        return requestSchema;
    }

    public String getRequestMediaType() {
        return requestMediaType;
    }

    public JsonNode getResponsesSchema() {
        return responsesSchema;
    }

    public JsonNode getSecurity() {
        return security;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
