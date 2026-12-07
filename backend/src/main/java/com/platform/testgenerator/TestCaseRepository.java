package com.platform.testgenerator;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.UUID;

@Repository("generatedTestCaseRepository")
public interface TestCaseRepository extends JpaRepository<TestCaseEntity, UUID> {
}
