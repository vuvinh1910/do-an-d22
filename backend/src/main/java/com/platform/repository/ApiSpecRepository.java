package com.platform.repository;

import com.platform.entity.ApiSpecEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.UUID;

@Repository
public interface ApiSpecRepository extends JpaRepository<ApiSpecEntity, UUID> {
    List<ApiSpecEntity> findByProjectId(UUID projectId);
}
