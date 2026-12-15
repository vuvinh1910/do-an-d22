package com.platform.repository;

import com.platform.entity.AiSuggestionEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

@Repository
public interface AiSuggestionRepository extends JpaRepository<AiSuggestionEntity, UUID> {
    List<AiSuggestionEntity> findByProjectIdOrderByCreatedAtDesc(UUID projectId);
    List<AiSuggestionEntity> findByProjectIdAndStatusOrderByCreatedAtDesc(UUID projectId, String status);
    List<AiSuggestionEntity> findByOperationIdOrderByCreatedAtDesc(UUID operationId);
    void deleteByOperationIdIn(Collection<UUID> operationIds);
}
