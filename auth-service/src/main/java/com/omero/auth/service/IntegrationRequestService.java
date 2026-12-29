package com.omero.auth.service;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.omero.auth.entity.IntegrationRequest;
import com.omero.auth.entity.User;
import com.omero.auth.repository.IntegrationRequestRepository;
import com.omero.auth.repository.UserRepository;
import jakarta.mail.internet.MimeMessage;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

@Service
public class IntegrationRequestService {

    private static final Logger log = LoggerFactory.getLogger(IntegrationRequestService.class);
    private static final Duration RETENTION = Duration.ofDays(365);
    private static final Set<String> KINDS = Set.of("integration", "catalog_link", "catalog_in_chat");
    private static final Set<String> SHOPS = Set.of("shopify", "woocommerce", "magento");
    private static final Set<String> DASH_SHOPS = Set.of("shopify", "woocommerce", "magento", "other");
    private static final Set<String> TARGETS = Set.of(
            "calendar", "crm", "products_db", "onprem_db", "erp", "proprietary_api");

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Body(String kind, String businessType, String target, String platform, String notes) {}

    private final IntegrationRequestRepository rows;
    private final UserRepository users;
    private final ObjectProvider<JavaMailSender> mailSender;
    private final String mailFrom;
    private final String inbox;

    public IntegrationRequestService(
            IntegrationRequestRepository rows,
            UserRepository users,
            ObjectProvider<JavaMailSender> mailSender,
            @Value("${app.mail-from:}") String mailFrom,
            @Value("${spring.mail.username:}") String smtpUser,
            @Value("${app.sales-inbox:business@telemaco.app}") String inbox) {
        this.rows = rows;
        this.users = users;
        this.mailSender = mailSender;
        this.mailFrom = mailFrom == null || mailFrom.isBlank() ? (smtpUser == null ? "" : smtpUser.trim()) : mailFrom.trim();
        this.inbox = inbox == null || inbox.isBlank() ? "business@telemaco.app" : inbox.trim();
    }

    public void fromDashboard(UUID userId, Body body) {
        User user = users.findById(userId).orElseThrow(() -> new SecurityException("Invalid credentials"));
        if (user.getTenantId() == null) {
            throw new IllegalArgumentException("Invalid request");
        }
        String kind = norm(body == null ? null : body.kind());
        if (!KINDS.contains(kind)) {
            throw new IllegalArgumentException("Invalid request");
        }
        String platform = kind.equals("catalog_in_chat") ? dashShop(body.platform()) : "";
        String target = kind.equals("integration") ? target(body.target()) : "";
        if (kind.equals("catalog_in_chat") && platform.isEmpty()) {
            throw new IllegalArgumentException("Invalid request");
        }
        if (kind.equals("integration") && target.isEmpty()) {
            throw new IllegalArgumentException("Invalid request");
        }
        submit(
                user.getTenantId(),
                user.getId(),
                user.getEmail(),
                user.getBusinessName(),
                body.businessType(),
                kind,
                platform,
                target,
                clean(body.notes()),
                "dashboard",
                null,
                true);
    }

    public void maybeFromSignup(
            UUID tenantId,
            UUID userId,
            String email,
            String company,
            String vertical,
            Map<String, String> profile) {
        if (profile == null) {
            return;
        }
        if ("integration".equalsIgnoreCase(profile.getOrDefault("activationMode", ""))) {
            String target = target(profile.get("integrationTarget"));
            if (target.isEmpty()) {
                return;
            }
            String jobs = profile.getOrDefault("integrationJobs", "").trim();
            String notes = jobs.isEmpty() ? "" : ("jobs=" + jobs);
            try {
                submit(
                        tenantId, userId, email, company, vertical,
                        "integration", "", target, notes, "signup",
                        profile.get("catalogUrl"), false);
            } catch (RuntimeException e) {
                log.warn("signup integration request skipped: {}", e.getClass().getSimpleName());
            }
            return;
        }
        if (!"in_chat".equalsIgnoreCase(profile.getOrDefault("purchaseMode", ""))) {
            return;
        }
        String shop = shop(profile.get("shopIntegration"));
        if (shop.isEmpty()) {
            return;
        }
        try {
            submit(
                    tenantId,
                    userId,
                    email,
                    company,
                    vertical,
                    "catalog_in_chat",
                    shop,
                    "",
                    "",
                    "signup",
                    profile.get("catalogUrl"),
                    false);
        } catch (RuntimeException e) {
            log.warn("signup integration request skipped: {}", e.getClass().getSimpleName());
        }
    }

    private void submit(
            UUID tenantId,
            UUID userId,
            String email,
            String company,
            String vertical,
            String kind,
            String platform,
            String target,
            String notes,
            String source,
            String catalogUrl,
            boolean failIfLost) {
        String plat = platform == null ? "" : platform;
        if (rows.existsByTenantIdAndKindAndPlatform(tenantId, kind, plat)) {
            return;
        }
        IntegrationRequest row = new IntegrationRequest();
        row.setTenantId(tenantId);
        row.setUserId(userId);
        row.setKind(kind);
        row.setPlatform(plat);
        row.setTarget(target == null || target.isBlank() ? null : target);
        row.setNotes(notes == null || notes.isBlank() ? null : notes);
        row.setSource(source);
        row.setCatalogUrl(catalogUrl == null || catalogUrl.isBlank() ? null : catalogUrl.trim());
        row.setEraseAfter(OffsetDateTime.now().plus(RETENTION));
        boolean stored = false;
        try {
            rows.saveAndFlush(row);
            stored = true;
        } catch (DataIntegrityViolationException ignored) {
            return;
        } catch (RuntimeException e) {
            log.warn("integration request persist failed: {}", e.getClass().getSimpleName());
        }
        boolean mailed = mail(email, company, vertical, kind, plat, target, notes, source, catalogUrl, tenantId);
        if (!stored && !mailed && failIfLost) {
            throw new IllegalStateException("Service unavailable");
        }
        if (!stored && !mailed) {
            log.warn("integration request lost tenant={} kind={}", tenantId, kind);
        }
    }

    private boolean mail(
            String email,
            String company,
            String vertical,
            String kind,
            String platform,
            String target,
            String notes,
            String source,
            String catalogUrl,
            UUID tenantId) {
        JavaMailSender sender = mailSender.getIfAvailable();
        if (sender == null || mailFrom.isBlank()) {
            log.warn("integration request mail skipped: SMTP not configured");
            return false;
        }
        StringBuilder body = new StringBuilder()
                .append("Richiesta integrazione e-commerce\n\n")
                .append("tenant:    ").append(tenantId).append('\n')
                .append("source:    ").append(source).append('\n')
                .append("kind:      ").append(kind).append('\n')
                .append("piattaforma: ").append(platform.isEmpty() ? "-" : platform).append('\n')
                .append("sistema:   ").append(target == null || target.isBlank() ? "-" : target).append('\n')
                .append("settore:   ").append(vertical == null || vertical.isBlank() ? "-" : vertical).append('\n')
                .append("azienda:   ").append(company == null || company.isBlank() ? "-" : company).append('\n')
                .append("email:     ").append(email == null ? "-" : email).append('\n')
                .append("catalogo:  ").append(catalogUrl == null || catalogUrl.isBlank() ? "-" : catalogUrl).append('\n');
        if (notes != null && !notes.isBlank()) {
            body.append("\nnote:\n").append(notes).append('\n');
        }
        try {
            MimeMessage mime = sender.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(mime, false, StandardCharsets.UTF_8.name());
            helper.setFrom(mailFrom);
            helper.setTo(inbox);
            if (email != null && email.contains("@")) {
                helper.setReplyTo(email);
            }
            helper.setSubject("[Telemaco] Integrazione " + kind + (platform.isEmpty() ? "" : " " + platform));
            helper.setText(body.toString(), false);
            sender.send(mime);
            return true;
        } catch (Exception e) {
            log.warn("integration request mail failed: {}", e.getClass().getSimpleName());
            return false;
        }
    }

    private static String shop(String raw) {
        String v = norm(raw);
        return SHOPS.contains(v) ? v : "";
    }

    private static String dashShop(String raw) {
        String v = norm(raw);
        return DASH_SHOPS.contains(v) ? v : "";
    }

    private static String target(String raw) {
        String v = norm(raw);
        return TARGETS.contains(v) ? v : "";
    }

    private static String norm(String raw) {
        return raw == null ? "" : raw.trim().toLowerCase(Locale.ROOT);
    }

    private static String clean(String raw) {
        if (raw == null) {
            return "";
        }
        String t = raw.replaceAll("[\\r\\n\\x00-\\x1f\\x7f]", " ").trim();
        return t.length() > 2000 ? t.substring(0, 2000) : t;
    }
}
