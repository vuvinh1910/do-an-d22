package com.platform.repository;

import com.platform.entity.TestResultEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

@Repository
public interface TestResultRepository extends JpaRepository<TestResultEntity, UUID> {
    List<TestResultEntity> findByTestRunIdOrderByCreatedAtAsc(UUID testRunId);
    long countByTestRunId(UUID testRunId);
    long countByTestRunIdAndStatus(UUID testRunId, String status);

    @Query("SELECT r.status, COUNT(r) FROM TestResultEntity r WHERE r.testRunId = :testRunId GROUP BY r.status")
    List<Object[]> countGroupedByStatus(@Param("testRunId") UUID testRunId);

    @Query("SELECT tc.testType, COUNT(r) FROM TestResultEntity r JOIN TestCaseEntity tc ON r.testCaseId = tc.id WHERE tc.projectId = :projectId GROUP BY tc.testType")
    List<Object[]> countGroupedByTestType(@Param("projectId") UUID projectId);

    @Query("SELECT r FROM TestResultEntity r JOIN TestRunEntity tr ON r.testRunId = tr.id WHERE tr.projectId = :projectId")
    List<TestResultEntity> findAllByProjectId(@Param("projectId") UUID projectId);

    @Modifying
    @Query("UPDATE TestResultEntity r SET r.testCaseId = null WHERE r.testCaseId IN :testCaseIds")
    int clearTestCaseReference(@Param("testCaseIds") Collection<UUID> testCaseIds);

    void deleteByTestRunId(UUID testRunId);
}
