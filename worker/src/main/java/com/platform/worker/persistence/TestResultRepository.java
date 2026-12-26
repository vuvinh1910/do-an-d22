package com.platform.worker.persistence;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

/** Repository Spring Data JPA thao tác trực tiếp với bảng test_results của PostgreSQL. */
public interface TestResultRepository extends JpaRepository<TestResultEntity, UUID> {
}