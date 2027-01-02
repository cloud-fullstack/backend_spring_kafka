package com.omero.auth.service;

import com.omero.auth.repository.TenantRepository;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

/** Writes trial_config_* after the registration transaction has committed. */
@Component
public class TenantTrialConfigTx {

    private final TenantRepository tenants;

    public TenantTrialConfigTx(TenantRepository tenants) {
        this.tenants = tenants;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void markApplied(UUID tenantId) {
        if (tenantId != null) {
            tenants.markTrialConfigApplied(tenantId);
        }
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void bumpAttempts(UUID tenantId) {
        if (tenantId != null) {
            tenants.bumpTrialConfigAttempts(tenantId);
        }
    }
}
