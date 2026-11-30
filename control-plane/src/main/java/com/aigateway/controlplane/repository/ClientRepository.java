package com.aigateway.controlplane.repository;

import com.aigateway.controlplane.domain.Client;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.UUID;

public interface ClientRepository extends JpaRepository<Client, UUID> {
}
