package com.platform.repository;

import com.platform.entity.ProjectEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface ProjectRepository extends JpaRepository<ProjectEntity, UUID> {
    List<ProjectEntity> findByCreatedByOrderByCreatedAtDesc(UUID createdBy);

    @Query("SELECT p FROM ProjectEntity p WHERE p.createdBy = :userId OR p.id IN (SELECT pm.projectId FROM ProjectMemberEntity pm WHERE pm.userId = :userId) ORDER BY p.createdAt DESC")
    List<ProjectEntity> findAllAccessibleByUser(@Param("userId") UUID userId);

    @Query("SELECT CASE WHEN COUNT(p) > 0 THEN true ELSE false END FROM ProjectEntity p WHERE p.id = :projectId AND (p.createdBy = :userId OR p.id IN (SELECT pm.projectId FROM ProjectMemberEntity pm WHERE pm.userId = :userId))")
    boolean isAccessibleByUser(@Param("projectId") UUID projectId, @Param("userId") UUID userId);
}
