package com.omero.auth.service;

import com.omero.auth.entity.Tenant;
import com.omero.auth.entity.TenantAddon;
import com.omero.auth.repository.SubscriptionPlanRepository;
import com.omero.auth.repository.TenantAddonRepository;
import com.omero.auth.repository.TenantRepository;
import com.omero.auth.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.ResponseEntity;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.client.RestTemplate;

import java.time.OffsetDateTime;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ChannelEntitlementClientTest {

    @Mock RestTemplate http;
    @Mock SubscriptionPlanRepository plans;
    @Mock TenantAddonRepository addons;
    @Mock UserRepository users;
    @Mock TenantRepository tenants;
    @Mock com.omero.auth.outbox.TenantOutbox outbox;
    @Mock TenantTrialConfigTx trialConfig;

    private ChannelEntitlementClient client;
    private final UUID tenantId = UUID.fromString("11111111-1111-1111-1111-111111111111");

    private Tenant pendingTrialTenant() {
        Tenant t = new Tenant();
        t.setId(tenantId);
        t.setStatus("demo");
        t.setTrialConfigPending(true);
        t.setTrialConfigAttempts(0);
        t.setTrialDays(7);
        t.setTrialStartedAt(OffsetDateTime.now());
        return t;
    }

    @BeforeEach
    void setUp() {
        client = new ChannelEntitlementClient(http, plans, addons, users, tenants, outbox, "", "", "", "dev", "");
    }

    @Test
    void activateAddonStealsInactiveManualRow() {
        TenantAddon existing = new TenantAddon();
        existing.setTenantId(tenantId);
        existing.setAddonCode("whatsapp");
        existing.setSource("manual");
        existing.setStatus("inactive");
        when(addons.findById(any())).thenReturn(Optional.of(existing));

        client.activateAddon(tenantId, "whatsapp", "stripe");

        ArgumentCaptor<TenantAddon> cap = ArgumentCaptor.forClass(TenantAddon.class);
        verify(addons).save(cap.capture());
        assertEquals("stripe", cap.getValue().getSource());
        assertEquals("active", cap.getValue().getStatus());
    }

    @Test
    void activateAddonLeavesOtherActiveSource() {
        TenantAddon existing = new TenantAddon();
        existing.setTenantId(tenantId);
        existing.setAddonCode("whatsapp");
        existing.setSource("lemon");
        existing.setStatus("active");
        when(addons.findById(any())).thenReturn(Optional.of(existing));

        client.activateAddon(tenantId, "whatsapp", "stripe");

        verify(addons, never()).save(any());
    }

    @Test
    void activateIcalWritesOutboxInSameCall() {
        when(addons.findById(any())).thenReturn(Optional.empty());
        client.activateAddon(tenantId, "ical_integration", "stripe");
        verify(addons).save(any());
        verify(outbox).enqueueFeature(tenantId, "ical_integration", true);
    }

    @Test
    void startTrialConfigPostsToLlm() {
        client = new ChannelEntitlementClient(
                http, plans, addons, users, tenants, outbox, "", "", "http://llm", "dev", "tok");
        client.setTrialConfigTx(trialConfig);
        when(tenants.findById(tenantId)).thenReturn(Optional.of(pendingTrialTenant()));
        client.startTrialConfig(tenantId, "vehicle");

        ArgumentCaptor<String> url = ArgumentCaptor.forClass(String.class);
        ArgumentCaptor<org.springframework.http.HttpEntity> entity =
                ArgumentCaptor.forClass(org.springframework.http.HttpEntity.class);
        verify(http).postForEntity(url.capture(), entity.capture(), eq(Void.class));
        assertEquals("http://llm/internal/tenant-config", url.getValue());
        @SuppressWarnings("unchecked")
        java.util.Map<String, Object> body =
                (java.util.Map<String, Object>) entity.getValue().getBody();
        assertEquals(7, body.get("trialDays"));
        assertEquals("vehicle", body.get("sector"));
        assertEquals("dev", body.get("env"));
        assertEquals("tok", entity.getValue().getHeaders().getFirst("X-Internal-Token"));
        verify(trialConfig).markApplied(tenantId);
    }

    @Test
    void startTrialConfigSkippedWithoutLlmUrl() {
        client.startTrialConfig(tenantId, "vehicle");
        verify(http, never()).postForEntity(any(), any(), any());
    }

    @Test
    void startTrialConfigWaitsForCommit() {
        client = new ChannelEntitlementClient(
                http, plans, addons, users, tenants, outbox, "", "", "http://llm", "dev", "tok");
        client.setTrialConfigTx(trialConfig);
        when(tenants.findById(tenantId)).thenReturn(Optional.of(pendingTrialTenant()));
        TransactionSynchronizationManager.initSynchronization();
        try {
            client.startTrialConfig(tenantId, "vehicle");
            verify(http, never()).postForEntity(any(), any(), any());
            for (TransactionSynchronization s : TransactionSynchronizationManager.getSynchronizations()) {
                s.afterCommit();
            }
            verify(http).postForEntity(eq("http://llm/internal/tenant-config"), any(), eq(Void.class));
        } finally {
            TransactionSynchronizationManager.clearSynchronization();
        }
    }

    @Test
    void catalogProbeSucceededRequiresJobMatch() {
        client = new ChannelEntitlementClient(
                http, plans, addons, users, tenants, outbox, "", "", "http://llm", "dev", "tok");
        String jobId = "aaaaaaaa-bbbb-4ccc-8ddd-eeeeeeeeeeee";
        when(http.getForEntity(eq("http://llm/api/scrape/probe/" + jobId), eq(Map.class)))
                .thenReturn(ResponseEntity.ok(Map.of(
                        "status", "done",
                        "url", "https://www.editore.example/catalogo",
                        "result", Map.of("verdict", "riuscito"))));
        assertTrue(client.catalogProbeSucceeded(jobId, "https://editore.example/catalogo"));
        assertFalse(client.catalogProbeSucceeded(jobId, "https://altro.example/"));
        assertFalse(client.catalogProbeSucceeded(null, "https://editore.example/catalogo"));
    }

    @Test
    void trialConfigFailureBumpsAttempts() {
        client = new ChannelEntitlementClient(
                http, plans, addons, users, tenants, outbox, "", "", "http://llm", "dev", "tok");
        client.setTrialConfigTx(trialConfig);
        when(tenants.findById(tenantId)).thenReturn(Optional.of(pendingTrialTenant()));
        when(http.postForEntity(any(String.class), any(), eq(Void.class)))
                .thenThrow(new RuntimeException("down"));
        client.startTrialConfig(tenantId, "publishing");
        verify(trialConfig).bumpAttempts(tenantId);
        verify(tenants, never()).save(any());
    }

    @Test
    void syncPlanPostsInstantIsoTrialEndsAt() {
        client = new ChannelEntitlementClient(
                http, plans, addons, users, tenants, outbox, "", "", "http://llm", "dev", "tok");
        Tenant t = new Tenant();
        t.setCreatedAt(OffsetDateTime.parse("2026-12-01T10:15:30+01:00"));
        t.setTrialStartedAt(OffsetDateTime.parse("2026-12-01T10:15:30+01:00"));
        t.setTrialDays(7);
        when(tenants.findById(tenantId)).thenReturn(Optional.of(t));
        when(users.findFirstByTenantIdAndTenantAdminTrue(tenantId)).thenReturn(Optional.empty());

        client.syncPlan(tenantId, "demo", "trial");

        ArgumentCaptor<org.springframework.http.HttpEntity> entity =
                ArgumentCaptor.forClass(org.springframework.http.HttpEntity.class);
        verify(http).postForEntity(
                eq("http://llm/internal/billing/entitlements"), entity.capture(), eq(Void.class));
        @SuppressWarnings("unchecked")
        Map<String, Object> body = (Map<String, Object>) entity.getValue().getBody();
        assertEquals("2026-12-08T09:15:30Z", body.get("trialEndsAt"));
        assertEquals(Boolean.FALSE, body.get("subscriptionActive"));
    }
}
