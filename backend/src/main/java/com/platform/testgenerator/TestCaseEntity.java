package com.platform.testgenerator;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import com.platform.openapi.ApiOperation;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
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

@Entity(name = "GeneratedTestCaseEntity")
@Table(name = "test_cases")
public class TestCaseEntity {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "project_id")
    private UUID projectId;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "operation_id")
    private ApiOperation operation;

    @Column(name = "suite_id")
    private UUID suiteId;

    @Column(nullable = false)
    private String name;

    @Enumerated(EnumType.STRING)
    @Column(name = "test_type", nullable = false, length = 50)
    private TestType testType;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "request_template", nullable = false)
    private JsonNode request;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "unchained_request")
    private JsonNode unchainedRequest;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "assertion_rules", nullable = false)
    private JsonNode assertions;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "extraction_rules")
    private JsonNode extractions;

    @Column(name = "order_index")
    private Integer orderIndex;

    @Column(name = "is_active")
    private Boolean active = true;

    @CreationTimestamp
    @Column(name = "created_at", updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at")
    private Instant updatedAt;

    protected TestCaseEntity() {
    }

    TestCaseEntity(ApiOperation operation, UUID suiteId, String name, TestType testType, int orderIndex,
                   JsonNode request, JsonNode assertions, JsonNode extractions) {
        this.operation = operation;
        this.projectId = operation != null && operation.getSpec() != null ? operation.getSpec().getProjectId() : null;
        this.suiteId = suiteId;
        this.name = name.substring(0, name.offsetByCodePoints(0, Math.min(name.codePointCount(0, name.length()), 255)));
        this.testType = testType;
        this.orderIndex = orderIndex;
        this.request = request;
        this.assertions = assertions;
        this.extractions = extractions;
        this.updatedAt = Instant.now();
    }

    public TestCaseDto toDto() {
        return new TestCaseDto(id, operation == null ? null : operation.getOperationId(), name, testType,
                orderIndex == null ? 0 : orderIndex, request.deepCopy(), assertions.deepCopy(), extractions());
    }

    UUID suiteId() {
        return suiteId;
    }

    UUID projectId() {
        if (projectId != null) {
            return projectId;
        }
        return operation == null || operation.getSpec() == null ? null : operation.getSpec().getProjectId();
    }

    JsonNode extractions() {
        return extractions == null ? JsonNodeFactory.instance.arrayNode() : extractions.deepCopy();
    }

    JsonNode requestBeforeChaining() {
        return (unchainedRequest == null ? request : unchainedRequest).deepCopy();
    }

    void configureStep(int orderIndex, JsonNode request, JsonNode extractions, JsonNode unchainedRequest) {
        this.orderIndex = orderIndex;
        this.request = request;
        this.extractions = extractions;
        this.unchainedRequest = unchainedRequest;
        this.updatedAt = Instant.now();
    }
}
