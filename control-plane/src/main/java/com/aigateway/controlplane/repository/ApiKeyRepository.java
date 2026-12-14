package com.aigateway.controlplane.repository;

import com.aigateway.controlplane.domain.ApiKey;
import com.aigateway.controlplane.domain.Client;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.UUID;

public interface ApiKeyRepository extends JpaRepository<ApiKey, UUID> {

    @Query("select k from ApiKey k join fetch k.client c join fetch c.plan where k.revokedAt is null and c.status = :status")
    List<ApiKey> findActive(@Param("status") Client.Status status);

    @Query("select count(k) from ApiKey k where k.revokedAt is null and k.client.status = :status")
    long countActive(@Param("status") Client.Status status);

    List<ApiKey> findByClientIdOrderByCreatedAtDesc(UUID clientId);

    List<ApiKey> findByClientIdAndRevokedAtIsNull(UUID clientId);
}
