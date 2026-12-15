package com.omero.auth.repository;

import com.omero.auth.entity.TenantAddon;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.UUID;

public interface TenantAddonRepository extends JpaRepository<TenantAddon, TenantAddon.Key> {
    boolean existsByTenantIdAndAddonCodeAndStatusIgnoreCase(UUID tenantId, String addonCode, String status);
    List<TenantAddon> findByTenantId(UUID tenantId);

    /** 0 = already claimed (two scheduler pods during rollout). */
    @Modifying(flushAutomatically = true)
    @Query(value = """
            INSERT INTO tenant_addons (tenant_id, addon_code, status, source)
            VALUES (:tenantId, :code, 'active', 'scheduler')
            ON CONFLICT (tenant_id, addon_code) DO NOTHING
            """, nativeQuery = true)
    int insertIgnore(@Param("tenantId") UUID tenantId, @Param("code") String code);
}
