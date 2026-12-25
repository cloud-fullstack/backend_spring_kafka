package com.omero.auth.repository;

import com.omero.auth.entity.IntegrationRequest;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface IntegrationRequestRepository extends JpaRepository<IntegrationRequest, UUID> {
    boolean existsByTenantIdAndKindAndPlatform(UUID tenantId, String kind, String platform);
}
