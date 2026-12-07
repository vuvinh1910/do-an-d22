package com.platform.openapi;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.CreationTimestamp;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "api_specs")
public class ApiSpec {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "project_id", nullable = false)
    private UUID projectId;

    @Column(nullable = false)
    private String title;

    @Column(length = 50)
    private String version;

    @Column(name = "raw_content", nullable = false, columnDefinition = "text")
    private String rawContent;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private SpecFormat format;

    @CreationTimestamp
    @Column(name = "created_at", updatable = false)
    private Instant createdAt;

    protected ApiSpec() {
    }

    ApiSpec(UUID projectId, String title, String version, String rawContent, SpecFormat format) {
        this.projectId = projectId;
        this.title = title;
        this.version = version;
        this.rawContent = rawContent;
        this.format = format;
    }

    public UUID getId() {
        return id;
    }

    public UUID getProjectId() {
        return projectId;
    }

    public String getTitle() {
        return title;
    }

    public String getVersion() {
        return version;
    }

    public String getRawContent() {
        return rawContent;
    }

    public SpecFormat getFormat() {
        return format;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
