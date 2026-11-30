package com.aigateway.controlplane.repository;

import com.aigateway.controlplane.domain.ApiKey;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.UUID;

public interface ApiKeyRepository extends JpaRepository<ApiKey, UUID> {
}
