package com.platform.repository;

import com.platform.entity.EnvironmentEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface EnvironmentRepository extends JpaRepository<EnvironmentEntity, UUID> {
    List<EnvironmentEntity> findByProjectIdOrderByCreatedAtAsc(UUID projectId);
    Optional<EnvironmentEntity> findByProjectIdAndIsDefaultTrue(UUID projectId);
    boolean existsByProjectIdAndName(UUID projectId, String name);
}
