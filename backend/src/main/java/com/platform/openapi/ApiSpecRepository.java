package com.platform.openapi;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface ApiSpecRepository extends JpaRepository<ApiSpec, UUID> {
}
