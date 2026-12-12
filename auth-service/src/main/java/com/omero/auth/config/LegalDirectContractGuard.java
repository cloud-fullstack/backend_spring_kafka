package com.omero.auth.config;

import jakarta.annotation.PostConstruct;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * {@code include-draft} on a prod {@code BILLING_ENV} would let customer signup
 * accept unpublished contract text on the shared telemaco_db.
 */
@Component
public class LegalDirectContractGuard {

    private static final Logger log = LoggerFactory.getLogger(LegalDirectContractGuard.class);

    private final boolean includeDraft;
    private final String billingEnv;

    public LegalDirectContractGuard(
            @Value("${legal.direct-contract.include-draft:false}") boolean includeDraft,
            @Value("${llm.entitlements-env:}") String billingEnv) {
        this.includeDraft = includeDraft;
        this.billingEnv = billingEnv == null ? "" : billingEnv.trim();
    }

    @PostConstruct
    void refuseDraftsInProduction() {
        if (!includeDraft) {
            return;
        }
        log.warn("legal.direct-contract.include-draft=true — DirectContractQuery can read draft rows");
        String env = billingEnv.toLowerCase();
        if ("prod".equals(env) || "production".equals(env) || "telemaco".equals(env)) {
            throw new IllegalStateException(
                    "LEGAL_DIRECT_CONTRACT_INCLUDE_DRAFT must be false when BILLING_ENV=" + billingEnv);
        }
    }
}
