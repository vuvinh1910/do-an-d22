package com.platform.testgenerator;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface TestCaseRepository extends JpaRepository<TestCaseEntity, UUID> {
}
