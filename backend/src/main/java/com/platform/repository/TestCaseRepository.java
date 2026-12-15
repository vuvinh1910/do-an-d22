package com.platform.repository;

import com.platform.entity.TestCaseEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

@Repository
public interface TestCaseRepository extends JpaRepository<TestCaseEntity, UUID> {
    List<TestCaseEntity> findByProjectIdOrderByOrderIndexAscCreatedAtAsc(UUID projectId);
    List<TestCaseEntity> findBySuiteIdOrderByOrderIndexAsc(UUID suiteId);
    List<TestCaseEntity> findByOperationIdIn(Collection<UUID> operationIds);

    @Query("SELECT tc FROM TestCaseEntity tc JOIN TestSuiteTestCaseEntity stc ON tc.id = stc.testCaseId WHERE stc.suiteId = :suiteId ORDER BY stc.orderIndex ASC, tc.createdAt ASC")
    List<TestCaseEntity> findByTestSuiteIdJoined(@Param("suiteId") UUID suiteId);

    long countByProjectId(UUID projectId);
}
