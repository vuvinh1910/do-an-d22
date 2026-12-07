package com.platform.openapi;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.UUID;

@Repository("openApiSpecRepository")
public interface ApiSpecRepository extends JpaRepository<ApiSpec, UUID> {
}
