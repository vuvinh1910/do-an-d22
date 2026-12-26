package com.platform.repository;

import com.platform.entity.TestRunEntity;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.UUID;

@Repository
public interface TestRunRepository extends JpaRepository<TestRunEntity, UUID> {
    List<TestRunEntity> findByProjectIdOrderByCreatedAtDesc(UUID projectId);
    List<TestRunEntity> findByProjectIdOrderByCreatedAtDesc(UUID projectId, Pageable pageable);
    List<TestRunEntity> findBySuiteIdOrderByCreatedAtDesc(UUID suiteId);
    List<TestRunEntity> findByProjectIdAndStatusOrderByCreatedAtDesc(UUID projectId, String status);
    List<TestRunEntity> findByProjectIdAndStatusIn(UUID projectId, List<String> statuses);

    long countByProjectId(UUID projectId);

    boolean existsByEnvironmentId(UUID environmentId);

    @Modifying
    @Query("UPDATE TestRunEntity tr SET tr.environmentId = null WHERE tr.environmentId = :environmentId")
    void clearEnvironmentReference(@Param("environmentId") UUID environmentId);

    @Query("SELECT COALESCE(SUM(tr.totalTests), 0) FROM TestRunEntity tr WHERE tr.projectId = :projectId")
    long sumTotalTestsByProjectId(@Param("projectId") UUID projectId);

    @Query("SELECT COALESCE(SUM(tr.passedTests), 0) FROM TestRunEntity tr WHERE tr.projectId = :projectId")
    long sumPassedTestsByProjectId(@Param("projectId") UUID projectId);

    @Query("SELECT COALESCE(SUM(tr.failedTests), 0) FROM TestRunEntity tr WHERE tr.projectId = :projectId")
    long sumFailedTestsByProjectId(@Param("projectId") UUID projectId);

    @Query("SELECT COALESCE(AVG(tr.durationMs), 0) FROM TestRunEntity tr WHERE tr.projectId = :projectId AND tr.status IN ('COMPLETED', 'FAILED') AND tr.durationMs > 0")
    double avgDurationMsByProjectId(@Param("projectId") UUID projectId);
}
