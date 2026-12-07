package com.platform.entity;

import com.fasterxml.jackson.databind.JsonNode;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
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
@Table(name = "api_operations")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ApiOperationEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "spec_id", nullable = false)
    private UUID specId;

    @Column(length = 10, nullable = false)
    private String method;

    @Column(length = 500, nullable = false)
    private String path;

    @Column(name = "operation_id")
    private String operationId;

    @Column(columnDefinition = "TEXT")
    private String summary;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(columnDefinition = "jsonb")
    private JsonNode parameters;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "request_schema", columnDefinition = "jsonb")
    private JsonNode requestSchema;

    @Column(name = "request_media_type", columnDefinition = "TEXT")
    private String requestMediaType;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "responses_schema", columnDefinition = "jsonb")
    private JsonNode responsesSchema;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(columnDefinition = "jsonb")
    private JsonNode security;

    @Column(name = "created_at", updatable = false)
    private Instant createdAt;

    @PrePersist
    public void onPrePersist() {
        if (createdAt == null) {
            createdAt = Instant.now();
        }
    }
}
