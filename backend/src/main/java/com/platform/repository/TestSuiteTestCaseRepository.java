package com.platform.repository;

import com.platform.entity.TestSuiteTestCaseEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface TestSuiteTestCaseRepository extends JpaRepository<TestSuiteTestCaseEntity, UUID> {
    List<TestSuiteTestCaseEntity> findBySuiteIdOrderByOrderIndexAsc(UUID suiteId);
    List<TestSuiteTestCaseEntity> findByTestCaseId(UUID testCaseId);
    Optional<TestSuiteTestCaseEntity> findBySuiteIdAndTestCaseId(UUID suiteId, UUID testCaseId);
    boolean existsBySuiteIdAndTestCaseId(UUID suiteId, UUID testCaseId);
    void deleteBySuiteIdAndTestCaseId(UUID suiteId, UUID testCaseId);
    void deleteBySuiteId(UUID suiteId);
    void deleteByTestCaseIdIn(Collection<UUID> testCaseIds);
    long countBySuiteId(UUID suiteId);
}
