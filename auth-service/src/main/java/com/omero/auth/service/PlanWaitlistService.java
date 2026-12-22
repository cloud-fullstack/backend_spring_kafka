package com.omero.auth.service;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import com.omero.auth.entity.PlanWaitlist;
import com.omero.auth.entity.SubscriptionPlan;
import com.omero.auth.repository.PlanWaitlistRepository;
import com.omero.auth.repository.SubscriptionPlanRepository;
import com.omero.auth.web.PlanNotAvailableException;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.Locale;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.regex.Pattern;

@Service
public class PlanWaitlistService {

    private static final int LIMIT = 8;
    private static final Pattern EMAIL = Pattern.compile(
            "^[a-z0-9._%+\\-]+@[a-z0-9.\\-]+\\.[a-z]{2,}$");
    private static final Duration RETENTION = Duration.ofDays(365);

    private final PlanWaitlistRepository waitlist;
    private final SubscriptionPlanRepository plans;
    private final Cache<String, AtomicInteger> hits = Caffeine.newBuilder()
            .expireAfterWrite(Duration.ofHours(1))
            .maximumSize(20_000)
            .build();

    public PlanWaitlistService(PlanWaitlistRepository waitlist, SubscriptionPlanRepository plans) {
        this.waitlist = waitlist;
        this.plans = plans;
    }

    public void join(String emailRaw, String planCodeRaw, UUID tenantId, HttpServletRequest request) {
        String ip = PartnerProgramService.clientIp(request);
        if (ip == null || ip.isBlank()) {
            ip = "anon";
        }
        int n = hits.get(ip, k -> new AtomicInteger()).incrementAndGet();
        if (n > LIMIT) {
            throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS, "Rate limit exceeded");
        }
        String email = emailRaw == null ? "" : emailRaw.replaceAll("[\\r\\n\\x00-\\x1f\\x7f]", "")
                .trim().toLowerCase(Locale.ROOT);
        String code = planCodeRaw == null ? "" : planCodeRaw.trim().toLowerCase(Locale.ROOT);
        if (email.isBlank() || !EMAIL.matcher(email).matches()) {
            throw new IllegalArgumentException("Invalid request");
        }
        SubscriptionPlan plan = plans.findByCodeIgnoreCase(code)
                .orElseThrow(() -> new IllegalArgumentException("Invalid request"));
        if (plan.catalogAvailable()) {
            throw new IllegalArgumentException("Invalid request");
        }
        if (!"coming_soon".equalsIgnoreCase(plan.featureStatus())) {
            throw new PlanNotAvailableException();
        }
        if (waitlist.existsByEmailIgnoreCaseAndPlanCodeIgnoreCase(email, plan.getCode())) {
            return;
        }
        PlanWaitlist row = new PlanWaitlist();
        row.setEmail(email);
        row.setPlanCode(plan.getCode());
        row.setTenantId(tenantId);
        row.setEraseAfter(OffsetDateTime.now().plus(RETENTION));
        try {
            waitlist.saveAndFlush(row);
        } catch (DataIntegrityViolationException ignored) {
            // Unique (lower(email), plan_code): concurrent duplicate.
        }
    }

}
