package com.platform.repository;

import com.platform.entity.EnvironmentVariableEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface EnvironmentVariableRepository extends JpaRepository<EnvironmentVariableEntity, UUID> {
    List<EnvironmentVariableEntity> findByEnvironmentIdOrderByKeyAsc(UUID environmentId);
    Optional<EnvironmentVariableEntity> findByEnvironmentIdAndKey(UUID environmentId, String key);
    boolean existsByEnvironmentIdAndKey(UUID environmentId, String key);
    void deleteByEnvironmentId(UUID environmentId);
}
