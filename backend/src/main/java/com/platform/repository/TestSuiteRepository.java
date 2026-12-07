package com.platform.repository;

import com.platform.entity.TestSuiteEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.UUID;

@Repository
public interface TestSuiteRepository extends JpaRepository<TestSuiteEntity, UUID> {
    List<TestSuiteEntity> findByProjectIdOrderByCreatedAtDesc(UUID projectId);
}
