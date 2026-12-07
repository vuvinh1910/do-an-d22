package com.platform.openapi;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.UUID;

@Repository("openApiOperationRepository")
public interface ApiOperationRepository extends JpaRepository<ApiOperation, UUID> {
    List<ApiOperation> findBySpecId(UUID specId);
}
