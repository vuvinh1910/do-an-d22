package com.platform.entity;

import com.fasterxml.jackson.databind.JsonNode;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "test_cases")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class TestCaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "project_id")
    private UUID projectId;

    @Column(name = "suite_id")
    private UUID suiteId;

    @Column(name = "operation_id")
    private UUID operationId;

    @Column(nullable = false)
    private String name;

    @Column(name = "test_type", length = 50, nullable = false)
    private String testType;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "request_template", columnDefinition = "jsonb", nullable = false)
    private JsonNode requestTemplate;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "unchained_request", columnDefinition = "jsonb")
    private JsonNode unchainedRequest;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "assertion_rules", columnDefinition = "jsonb", nullable = false)
    private JsonNode assertionRules;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "extraction_rules", columnDefinition = "jsonb")
    private JsonNode extractionRules;

    @Column(name = "order_index")
    @Builder.Default
    private Integer orderIndex = 0;

    @Column(name = "is_active")
    @Builder.Default
    private Boolean isActive = true;

    @Column(name = "created_at", updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at")
    private Instant updatedAt;

    @PrePersist
    public void onPrePersist() {
        if (createdAt == null) {
            createdAt = Instant.now();
        }
        if (updatedAt == null) {
            updatedAt = Instant.now();
        }
    }

    @PreUpdate
    public void onPreUpdate() {
        updatedAt = Instant.now();
    }
}
