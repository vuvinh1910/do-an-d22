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
@Table(name = "test_results")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class TestResultEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "test_run_id", nullable = false)
    private UUID testRunId;

    @Column(name = "test_case_id")
    private UUID testCaseId;

    @Column(length = 20, nullable = false)
    private String status; // PASSED, FAILED, ERROR, SKIPPED

    @Column(name = "http_status")
    private Integer httpStatus;

    @Column(name = "response_time_ms")
    private Long responseTimeMs;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "request_sent", columnDefinition = "jsonb")
    private JsonNode requestSent;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "response_received", columnDefinition = "jsonb")
    private JsonNode responseReceived;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "assertion_details", columnDefinition = "jsonb")
    private JsonNode assertionDetails;

    @Column(name = "error_message", columnDefinition = "TEXT")
    private String errorMessage;

    @Column(name = "created_at", updatable = false)
    private Instant createdAt;

    @PrePersist
    public void onPrePersist() {
        if (createdAt == null) {
            createdAt = Instant.now();
        }
    }
}
