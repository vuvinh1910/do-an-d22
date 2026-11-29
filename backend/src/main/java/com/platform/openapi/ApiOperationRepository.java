package com.platform.openapi;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface ApiOperationRepository extends JpaRepository<ApiOperation, UUID> {
    List<ApiOperation> findBySpecId(UUID specId);
}
