package com.omero.auth.service;

import com.omero.auth.entity.SubscriptionPlan;
import com.omero.auth.entity.Tenant;
import com.omero.auth.entity.TenantAddon;
import com.omero.auth.entity.User;
import com.omero.auth.repository.SubscriptionPlanRepository;
import com.omero.auth.repository.TenantAddonRepository;
import com.omero.auth.repository.TenantRepository;
import com.omero.auth.repository.UserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import com.omero.auth.outbox.TenantOutbox;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestTemplate;

import java.util.HashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

@Component
public class ChannelEntitlementClient {

    private static final Logger log = LoggerFactory.getLogger(ChannelEntitlementClient.class);
    private static final Set<String> WA_PLANS = Set.of("gold", "platinum");
    private static final Set<String> LLM_FEATURES = Set.of("ical_integration", "vehicle_api", "jolly");

    private final RestTemplate http;
    private final SubscriptionPlanRepository plans;
    private final TenantAddonRepository addons;
    private final UserRepository users;
    private final TenantRepository tenants;
    private final String url;
    private final String token;
    private final String llmUrl;
    private final String billingEnv;
    private final String llmToken;

    private final TenantOutbox outbox;
    private TenantTrialConfigTx trialConfig;
    private RestTemplate probeHttp;
    private static final int TRIAL_CONFIG_MAX_ATTEMPTS = 8;
    private final Set<UUID> channelsUnreachableLogged = ConcurrentHashMap.newKeySet();
    private final Set<UUID> widgetSyncLogged = ConcurrentHashMap.newKeySet();
    private final Set<UUID> usageFailedLogged = ConcurrentHashMap.newKeySet();

    public ChannelEntitlementClient(
            RestTemplate http,
            SubscriptionPlanRepository plans,
            TenantAddonRepository addons,
            UserRepository users,
            TenantRepository tenants,
            TenantOutbox outbox,
            @Value("${channels.internal-url:}") String url,
            @Value("${channels.internal-token:}") String token,
            @Value("${llm.entitlements-url:}") String llmUrl,
            @Value("${llm.entitlements-env:}") String billingEnv,
            @Value("${llm.internal-token:}") String llmToken) {
        this.http = http;
        this.plans = plans;
        this.addons = addons;
        this.users = users;
        this.tenants = tenants;
        this.outbox = outbox;
        this.url = url == null ? "" : url.trim();
        this.token = token == null ? "" : token;
        this.llmUrl = llmUrl == null ? "" : llmUrl.trim();
        this.billingEnv = billingEnv == null ? "" : billingEnv.trim().toLowerCase(Locale.ROOT);
        this.llmToken = llmToken == null ? "" : llmToken;
    }

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    void setTrialConfigTx(TenantTrialConfigTx trialConfig) {
        this.trialConfig = trialConfig;
    }

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    @org.springframework.beans.factory.annotation.Qualifier("llmProbeRestTemplate")
    void setProbeHttp(RestTemplate probeHttp) {
        this.probeHttp = probeHttp;
    }

    @jakarta.annotation.PostConstruct
    void checkEnv() {
        if (!llmUrl.isBlank() && !Set.of("dev", "prod").contains(billingEnv)) {
            throw new IllegalStateException("llm.entitlements-env deve essere dev o prod");
        }
    }

    public void startTrialConfig(UUID tenantId, String sector) {
        if (tenantId == null || llmUrl.isBlank()) {
            return;
        }
        Runnable run = () -> postTrialConfig(tenantId, sector);
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    run.run();
                }
            });
        } else {
            run.run();
        }
    }

    /**
     * GET job in-memory on backend-llm (TTL 30 min). Fail-closed if missing, replica miss,
     * or host mismatch. Client {@code scrapeVerdict} is ignored.
     */
    public boolean catalogProbeSucceeded(String jobId, String catalogUrl) {
        if (llmUrl.isBlank() || jobId == null || catalogUrl == null || catalogUrl.isBlank()) {
            return false;
        }
        String id = jobId.trim().toLowerCase(Locale.ROOT);
        if (!id.matches("[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}")) {
            return false;
        }
        try {
            RestTemplate client = probeHttp != null ? probeHttp : http;
            @SuppressWarnings("unchecked")
            var resp = client.getForEntity(
                    llmUrl.replaceAll("/$", "") + "/api/scrape/probe/" + id,
                    Map.class);
            Map<?, ?> body = resp.getBody();
            if (body == null || !"done".equals(String.valueOf(body.get("status")))) {
                return false;
            }
            if (!samePublicHost(String.valueOf(body.get("url")), catalogUrl)) {
                return false;
            }
            Object result = body.get("result");
            if (!(result instanceof Map<?, ?> r)) {
                return false;
            }
            return "riuscito".equalsIgnoreCase(String.valueOf(r.get("verdict")));
        } catch (Exception e) {
            log.warn("catalog probe lookup failed: {}", e.getClass().getSimpleName());
            return false;
        }
    }

    static boolean samePublicHost(String a, String b) {
        String ha = publicHost(a);
        String hb = publicHost(b);
        return !ha.isEmpty() && ha.equals(hb);
    }

    private static String publicHost(String raw) {
        try {
            java.net.URI u = java.net.URI.create(raw == null ? "" : raw.trim());
            String h = u.getHost();
            if (h == null || h.isBlank()) {
                return "";
            }
            h = h.toLowerCase(Locale.ROOT);
            return h.startsWith("www.") ? h.substring(4) : h;
        } catch (Exception e) {
            return "";
        }
    }

    void postTrialConfig(UUID tenantId, String sector) {
        Tenant t = tenants.findById(tenantId).orElse(null);
        if (t == null) {
            return;
        }
        if (!Boolean.TRUE.equals(t.getTrialConfigPending())) {
            return;
        }
        if (skipExpiredOrPaidTrial(t)) {
            markTrialConfigApplied(tenantId);
            return;
        }
        int attempts = t.getTrialConfigAttempts() == null ? 0 : t.getTrialConfigAttempts();
        if (attempts >= TRIAL_CONFIG_MAX_ATTEMPTS) {
            log.warn("llm trial config abandoned tenant={} attempts={}", tenantId, attempts);
            return;
        }
        try {
            HttpHeaders h = new HttpHeaders();
            h.setContentType(MediaType.APPLICATION_JSON);
            h.set("X-Internal-Token", llmToken);
            java.util.HashMap<String, Object> body = new java.util.HashMap<>();
            body.put("tenantId", tenantId.toString());
            body.put("sector", sector == null ? "" : sector);
            body.put("trialDays", t.getTrialDays() != null && t.getTrialDays() > 0
                    ? t.getTrialDays() : SectorOnboarding.DEMO_TRIAL_DAYS);
            body.put("env", billingEnv);
            http.postForEntity(
                    llmUrl.replaceAll("/$", "") + "/internal/tenant-config",
                    new HttpEntity<>(body, h),
                    Void.class);
            markTrialConfigApplied(tenantId);
        } catch (Exception e) {
            log.warn("llm trial config failed tenant={}: {}", tenantId, e.getClass().getSimpleName());
            if (trialConfig != null) {
                trialConfig.bumpAttempts(tenantId);
            }
        }
    }

    private boolean skipExpiredOrPaidTrial(Tenant t) {
        if ("active".equalsIgnoreCase(t.getStatus())) {
            return true;
        }
        if (t.getTrialStartedAt() == null) {
            return true;
        }
        int days = t.getTrialDays() != null && t.getTrialDays() > 0
                ? t.getTrialDays() : SectorOnboarding.DEMO_TRIAL_DAYS;
        return t.getTrialStartedAt().plusDays(days).isBefore(java.time.OffsetDateTime.now());
    }

    private void markTrialConfigApplied(UUID tenantId) {
        if (trialConfig != null) {
            trialConfig.markApplied(tenantId);
        }
    }

    public void syncAfterCommit(UUID tenantId, String planCode, String tenantStatus) {
        if (tenantId == null) {
            return;
        }
        Runnable run = () -> syncPlan(tenantId, planCode, tenantStatus);
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    run.run();
                }
            });
        } else {
            run.run();
        }
    }

    public void syncPlan(UUID tenantId, String planCode, String tenantStatus) {
        if (tenantId == null) {
            return;
        }
        if (!url.isBlank()) {
            boolean included = whatsappIncluded(planCode)
                    || addons.existsByTenantIdAndAddonCodeAndStatusIgnoreCase(tenantId, "whatsapp", "active");
            boolean wa = included && "active".equalsIgnoreCase(tenantStatus);
            try {
                HttpHeaders h = new HttpHeaders();
                h.setContentType(MediaType.APPLICATION_JSON);
                h.set("X-Internal-Token", token);
                http.postForEntity(
                        url.replaceAll("/$", "") + "/internal/whatsapp/entitlements",
                        new HttpEntity<>(Map.of("tenantId", tenantId.toString(), "whatsapp", wa), h),
                        Void.class);
            } catch (Exception e) {
                logChannelsFailure(tenantId, e);
            }
        }
        syncWidget(tenantId, planCode, tenantStatus);
    }

    @Transactional
    public void activateAddon(UUID tenantId, String code) {
        activateAddon(tenantId, code, "stripe");
    }

    /**
     * StripeWebhookService.activateIcal
     *   → ChannelEntitlementClient.activateAddon  @Transactional
     *       ├── addons.save(row)                  INSERT tenant_addons
     *       └── outbox.enqueueFeature()           INSERT outbox_events  ← stessa TX
     *   COMMIT ─────────────────────────────────────────────────────────────
     */
    @Transactional
    public void activateAddon(UUID tenantId, String code, String source) {
        if (tenantId == null || code == null || code.isBlank()) {
            return;
        }
        TenantAddon.Key key = new TenantAddon.Key();
        key.setTenantId(tenantId);
        key.setAddonCode(code.toLowerCase(Locale.ROOT));
        TenantAddon existing = addons.findById(key).orElse(null);
        String origin = source == null ? "manual" : source;
        if (existing != null) {
            String rowSource = existing.getSource() == null || existing.getSource().isBlank()
                    ? "manual" : existing.getSource();
            boolean otherActive = !origin.equalsIgnoreCase(rowSource)
                    && "active".equalsIgnoreCase(existing.getStatus());
            if (otherActive) {
                return;
            }
            existing.setSource(origin);
            existing.setStatus("active");
            addons.save(existing);
            publishIcal(tenantId, code, true);
            return;
        }
        TenantAddon row = new TenantAddon();
        row.setTenantId(tenantId);
        row.setAddonCode(code.toLowerCase(Locale.ROOT));
        row.setStatus("active");
        row.setSource(origin);
        addons.save(row);
        publishIcal(tenantId, code, true);
    }

    /** enqueueFeature: INSERT outbox_events, stessa TX di addons.save. Non XADD. */
    private void publishIcal(UUID tenantId, String code, boolean enable) {
        if (code != null && LLM_FEATURES.contains(code.toLowerCase(Locale.ROOT))) {
            outbox.enqueueFeature(tenantId, code.toLowerCase(Locale.ROOT), enable);
        }
    }

    @Transactional
    public void deactivateAddon(UUID tenantId, String code) {
        deactivateAddon(tenantId, code, null);
    }

    @Transactional
    public void deactivateAddon(UUID tenantId, String code, String source) {
        if (tenantId == null || code == null) {
            return;
        }
        TenantAddon.Key key = new TenantAddon.Key();
        key.setTenantId(tenantId);
        key.setAddonCode(code.toLowerCase(Locale.ROOT));
        addons.findById(key).ifPresent(row -> {
            if (source != null && row.getSource() != null && !source.equalsIgnoreCase(row.getSource())) {
                return;
            }
            row.setStatus("inactive");
            addons.save(row);
            publishIcal(tenantId, code, false);
        });
    }

    public void replaceAddons(UUID tenantId, Set<String> activeCodes) {
        replaceAddons(tenantId, activeCodes, "stripe");
    }

    public void replaceAddons(UUID tenantId, Set<String> activeCodes, String source) {
        if (tenantId == null) {
            return;
        }
        String origin = source == null ? "stripe" : source.toLowerCase(Locale.ROOT);
        Set<String> want = new HashSet<>();
        if (activeCodes != null) {
            for (String code : activeCodes) {
                if (code != null && !code.isBlank()) {
                    want.add(code.toLowerCase(Locale.ROOT));
                }
            }
        }
        Set<String> seen = new HashSet<>();
        for (TenantAddon row : addons.findByTenantId(tenantId)) {
            String rowSource = row.getSource() == null || row.getSource().isBlank() ? "manual" : row.getSource();
            if (!origin.equalsIgnoreCase(rowSource)) {
                continue;
            }
            String code = row.getAddonCode() == null ? "" : row.getAddonCode().toLowerCase(Locale.ROOT);
            seen.add(code);
            if (want.contains(code)) {
                if (!"active".equalsIgnoreCase(row.getStatus())) {
                    row.setStatus("active");
                    addons.save(row);
                }
            } else if ("active".equalsIgnoreCase(row.getStatus())) {
                row.setStatus("inactive");
                addons.save(row);
            }
        }
        for (String code : want) {
            if (!seen.contains(code)) {
                activateAddon(tenantId, code, origin);
            }
        }
    }

    // Con replicaCount > 1 serve ShedLock, come per commissioni/payout.
    @Scheduled(cron = "0 15 * * * *")
    public void reconcileHourly() {
        if (url.isBlank() && llmUrl.isBlank()) {
            return;
        }
        for (Tenant t : tenants.findAll()) {
            users.findFirstByTenantIdAndTenantAdminTrue(t.getId()).ifPresent(admin ->
                    syncPlan(t.getId(), admin.getPlanId(), t.getStatus() == null ? "" : t.getStatus()));
        }
        if (!llmUrl.isBlank()) {
            for (Tenant t : tenants.findByTrialConfigPendingTrue()) {
                if (t.getTrialStartedAt() != null) {
                    postTrialConfig(t.getId(), t.getBusinessType());
                }
            }
        }
    }

    public void purgeOperationalData(UUID tenantId) {
        if (tenantId == null) {
            return;
        }
        if (!url.isBlank()) {
            try {
                HttpHeaders h = new HttpHeaders();
                h.setContentType(MediaType.APPLICATION_JSON);
                h.set("X-Internal-Token", token);
                http.postForEntity(
                        url.replaceAll("/$", "") + "/internal/whatsapp/purge",
                        new HttpEntity<>(Map.of("tenantId", tenantId.toString()), h),
                        Void.class);
            } catch (Exception e) {
                log.warn("channels purge failed tenant={}: {}", tenantId, e.getMessage());
            }
        }
        if (!llmUrl.isBlank() && Set.of("dev", "prod").contains(billingEnv)) {
            try {
                HttpHeaders h = new HttpHeaders();
                h.setContentType(MediaType.APPLICATION_JSON);
                h.set("X-Internal-Token", llmToken);
                http.postForEntity(
                        llmUrl.replaceAll("/$", "") + "/internal/billing/purge-tenant",
                        new HttpEntity<>(Map.of(
                                "tenantId", tenantId.toString(),
                                "env", billingEnv), h),
                        Void.class);
            } catch (Exception e) {
                log.warn("llm tenant purge failed tenant={}", tenantId);
            }
        }
    }

    private void syncWidget(UUID tenantId, String planCode, String tenantStatus) {
        if (tenantId == null || llmUrl.isBlank()) {
            return;
        }
        boolean active = "active".equalsIgnoreCase(tenantStatus);
        try {
            HttpHeaders h = new HttpHeaders();
            h.setContentType(MediaType.APPLICATION_JSON);
            h.set("X-Internal-Token", llmToken);
            java.util.HashMap<String, Object> body = new java.util.HashMap<>();
            body.put("tenantId", tenantId.toString());
            body.put("plan", planCode == null ? "" : planCode);
            body.put("subscriptionActive", active);
            body.put("env", billingEnv);
            users.findFirstByTenantIdAndTenantAdminTrue(tenantId)
                    .ifPresent(u -> body.put("userId", u.getId().toString()));
            Tenant t = tenants.findById(tenantId).orElse(null);
            if (t != null && !active && t.getTrialStartedAt() != null) {
                int days = t.getTrialDays() != null && t.getTrialDays() > 0
                        ? t.getTrialDays() : SectorOnboarding.DEMO_TRIAL_DAYS;
                // Instant ISO-8601 with Z — Postgres $5::text::timestamptz rejects millis
                // and reads naive LocalDateTime in session TZ (UTC on the node).
                body.put("trialEndsAt", t.getTrialStartedAt().plusDays(days).toInstant().toString());
            }
            http.postForEntity(
                    llmUrl.replaceAll("/$", "") + "/internal/billing/entitlements",
                    new HttpEntity<>(body, h),
                    Void.class);
        } catch (Exception e) {
            logWidgetFailure(tenantId, e);
        }
    }

    private void logWidgetFailure(UUID tenantId, Exception e) {
        String msg = e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage();
        if (!widgetSyncLogged.add(tenantId)) {
            log.debug("widget entitlement sync failed tenant={}: {}", tenantId, msg);
            return;
        }
        log.warn("widget entitlement sync failed tenant={}: {}", tenantId, msg);
    }

    private void logUsageFailure(UUID tenantId, Exception e) {
        String msg = e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage();
        if (tenantId != null && !usageFailedLogged.add(tenantId)) {
            log.debug("llm usage failed tenant={}: {}", tenantId, msg);
            return;
        }
        log.warn("llm usage failed tenant={}: {}", tenantId, msg);
    }

    private void logChannelsFailure(UUID tenantId, Exception e) {
        String msg = e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage();
        boolean skipRepeat = e instanceof ResourceAccessException
                || (e instanceof HttpClientErrorException h && h.getStatusCode().is4xxClientError());
        if (skipRepeat && !channelsUnreachableLogged.add(tenantId)) {
            log.debug("channels entitlement sync failed tenant={}: {}", tenantId, msg);
            return;
        }
        log.warn("channels entitlement sync failed tenant={}: {}", tenantId, msg);
    }

    /** Conversazioni già conteggiate in Redis (backend_llm). 0 se LLM irraggiungibile. */
    public int conversationUsed(UUID tenantId, String planCode, String sector) {
        if (tenantId == null || llmUrl.isBlank() || !Set.of("dev", "prod").contains(billingEnv)) {
            return 0;
        }
        try {
            HttpHeaders h = new HttpHeaders();
            h.setContentType(MediaType.APPLICATION_JSON);
            h.set("X-Internal-Token", llmToken);
            Map<String, Object> body = new java.util.HashMap<>();
            body.put("tenantId", tenantId.toString());
            body.put("plan", planCode == null ? "demo" : planCode);
            body.put("sector", sector == null ? "" : sector);
            body.put("env", billingEnv);
            var resp = http.postForEntity(
                    llmUrl.replaceAll("/$", "") + "/internal/billing/usage",
                    new HttpEntity<>(body, h),
                    Map.class);
            Map<?, ?> payload = resp.getBody();
            if (payload == null || !(payload.get("used") instanceof Number n)) {
                return 0;
            }
            return Math.max(0, n.intValue());
        } catch (Exception e) {
            logUsageFailure(tenantId, e);
            return 0;
        }
    }

    private boolean whatsappIncluded(String planCode) {
        String code = planCode == null ? "" : planCode.trim().toLowerCase(Locale.ROOT);
        if (WA_PLANS.contains(code)) {
            return true;
        }
        SubscriptionPlan plan = plans.findByCodeIgnoreCase(code).orElse(null);
        if (plan == null || plan.getFeatures() == null) {
            return false;
        }
        return Boolean.TRUE.equals(plan.getFeatures().get("whatsapp_included"));
    }
}
