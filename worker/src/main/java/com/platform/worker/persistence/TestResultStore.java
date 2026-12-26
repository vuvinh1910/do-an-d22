package com.platform.worker.persistence;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.platform.worker.result.TestResultMapper;
import com.platform.worker.runtime.SequentialExecution.StepResult;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.util.UUID;

/**
 * Tầng lưu trữ kết quả vào PostgreSQL (chạy trong giao dịch @Transactional trên luồng boundedElastic).
 * Mọi kết quả thô (StepResult) đều bắt buộc đi qua TestResultMapper để che [REDACTED] trước khi lưu DB.
 */
@Service
public class TestResultStore {
    private final TestResultRepository repository;
    private final ObjectMapper json;
    private final TestResultMapper mapper;

    public TestResultStore(TestResultRepository repository, ObjectMapper json) {
        this(repository, json, TestResultMapper.RedactionMode.FULL);
    }

    @Autowired
    public TestResultStore(
            TestResultRepository repository,
            ObjectMapper json,
            @Value("${app.worker.redaction-mode:SENSITIVE_ONLY}") TestResultMapper.RedactionMode redactionMode
    ) {
        this.repository = java.util.Objects.requireNonNull(repository);
        this.json = java.util.Objects.requireNonNull(json).copy();
        this.mapper = new TestResultMapper(Clock.systemUTC(), redactionMode);
    }

    /** Che dữ liệu nhạy cảm bằng TestResultMapper rồi chèn ngay 1 bản ghi kết quả mới xuống bảng test_results. */
    @Transactional
    public UUID save(UUID testRunId, UUID testCaseId, String name, String testType, StepResult raw) {
        var safe = mapper.map(testRunId, testCaseId, name, testType, raw);
        UUID id = UUID.randomUUID();
        var entity = new TestResultEntity(id, safe, json.valueToTree(safe.assertionResults()));
        repository.saveAndFlush(entity);
        return id;
    }
}