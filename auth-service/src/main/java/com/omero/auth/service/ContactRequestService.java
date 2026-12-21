package com.omero.auth.service;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import jakarta.mail.internet.MimeMessage;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.LongSupplier;
import java.util.regex.Pattern;

@Service
public class ContactRequestService {

    private static final Logger log = LoggerFactory.getLogger(ContactRequestService.class);

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record ContactRequest(
            String kind,
            String sector,
            String country,
            String language,
            String email,
            String phone,
            String message,
            String turnstileToken,
            String website) {}

    static final Set<String> KINDS = Set.of("email", "callback");
    static final Map<String, String> SECTORS = Map.of(
            "real_estate", "Agenzia immobiliare",
            "studio_documenti", "Studio & Documenti",
            "publishing", "Casa editrice",
            "other", "Altro");

    private static final Pattern EMAIL = Pattern.compile("^[^\\s@<>\"',;]+@[^\\s@<>\"',;]+\\.[^\\s@<>\"',;]+$");
    private static final Pattern PHONE = Pattern.compile("^[+\\d][\\d\\s().-]*$");
    private static final Pattern CC = Pattern.compile("^[A-Za-z]{2}$");

    static final int IP_LIMIT = 5;
    static final int EMAIL_LIMIT = 3;
    static final long WINDOW_MS = 60L * 60 * 1000;

    private final TurnstileService turnstileService;
    private final ObjectProvider<JavaMailSender> mailSender;
    private final String mailFrom;
    private final String inbox;
    private final LongSupplier clock;
    private final Map<String, Deque<Long>> hits = new ConcurrentHashMap<>();

    @Autowired
    public ContactRequestService(
            TurnstileService turnstileService,
            ObjectProvider<JavaMailSender> mailSender,
            @Value("${app.mail-from:}") String mailFrom,
            @Value("${spring.mail.username:}") String smtpUser,
            @Value("${app.sales-inbox:commerciale@telemaco.app}") String inbox) {
        this(turnstileService, mailSender, mailFrom.isBlank() ? smtpUser : mailFrom, inbox,
                System::currentTimeMillis);
    }

    ContactRequestService(TurnstileService turnstileService, ObjectProvider<JavaMailSender> mailSender,
                          String mailFrom, String inbox, LongSupplier clock) {
        this.turnstileService = turnstileService;
        this.mailSender = mailSender;
        this.mailFrom = mailFrom == null ? "" : mailFrom.trim();
        this.inbox = inbox;
        this.clock = clock;
    }

    public void submit(ContactRequest r, String ip) {
        if (r == null) {
            throw new IllegalArgumentException("Invalid contact request");
        }
        if (r.website() != null && !r.website().isBlank()) {
            return;
        }
        if (!turnstileService.verify(r.turnstileToken())) {
            throw new IllegalArgumentException("Security verification failed");
        }

        String kind = r.kind() == null ? "" : r.kind().trim();
        String sector = r.sector() == null ? "" : r.sector().trim();
        String email = r.email() == null ? "" : r.email().trim();
        if (!KINDS.contains(kind) || !SECTORS.containsKey(sector)
                || email.length() > 254 || !EMAIL.matcher(email).matches()) {
            throw new IllegalArgumentException("Invalid contact request");
        }
        String phone = "";
        String message = "";
        if ("callback".equals(kind)) {
            phone = r.phone() == null ? "" : r.phone().trim();
            int digits = phone.replaceAll("\\D", "").length();
            if (phone.length() > 32 || !PHONE.matcher(phone).matches() || digits < 7 || digits > 15) {
                throw new IllegalArgumentException("Invalid contact request");
            }
        } else {
            message = r.message() == null ? "" : r.message().trim();
            if (message.length() < 10 || message.length() > 2000) {
                throw new IllegalArgumentException("Invalid contact request");
            }
        }
        String country = r.country() != null && CC.matcher(r.country().trim()).matches()
                ? r.country().trim().toUpperCase() : "--";
        String langRaw = r.language() == null ? "" : r.language().trim();
        String lang = langRaw.length() >= 2 && CC.matcher(langRaw.substring(0, 2)).matches()
                ? langRaw.substring(0, 2).toLowerCase() : "--";

        throttle("ip:" + (ip == null ? "?" : ip), IP_LIMIT);
        throttle("em:" + email.toLowerCase(), EMAIL_LIMIT);

        send(kind, sector, country, lang, email, phone, message);
        log.info("Contact request sent kind={} sector={} country={}", kind, sector, country);
    }

    private void send(String kind, String sector, String country, String lang,
                      String email, String phone, String message) {
        JavaMailSender sender = mailSender.getIfAvailable();
        if (sender == null || mailFrom.isBlank()) {
            log.warn("Contact request not sent: SMTP not configured");
            throw new IllegalStateException("Service unavailable");
        }
        String what = "callback".equals(kind) ? "richiamata" : "email";
        StringBuilder body = new StringBuilder()
                .append("Nuova richiesta di contatto dal sito\n\n")
                .append("Settore:   ").append(SECTORS.get(sector)).append('\n')
                .append("Paese:     ").append(country).append('\n')
                .append("Lingua:    ").append(lang).append('\n')
                .append("Modalità:  ").append(what).append('\n')
                .append("Email:     ").append(email).append('\n');
        if (!phone.isEmpty()) {
            body.append("Telefono:  ").append(phone).append('\n');
        }
        if (!message.isEmpty()) {
            body.append("\nEsigenza:\n").append(message).append('\n');
        }
        try {
            MimeMessage mime = sender.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(mime, false, StandardCharsets.UTF_8.name());
            helper.setFrom(mailFrom);
            helper.setTo(inbox);
            helper.setReplyTo(email);
            helper.setSubject("[Telemaco] Contatto " + SECTORS.get(sector) + " (" + what + ")");
            helper.setText(body.toString(), false);
            sender.send(mime);
        } catch (Exception e) {
            log.warn("Contact request mail failed: {}", e.getClass().getSimpleName());
            throw new IllegalStateException("Service unavailable");
        }
    }

    private void throttle(String key, int limit) {
        long now = clock.getAsLong();
        Deque<Long> q = hits.computeIfAbsent(key, k -> new ArrayDeque<>());
        synchronized (q) {
            while (!q.isEmpty() && now - q.peekFirst() > WINDOW_MS) {
                q.pollFirst();
            }
            if (q.size() >= limit) {
                throw new IllegalArgumentException("Too many attempts");
            }
            q.addLast(now);
        }
        if (hits.size() > 10_000) {
            hits.entrySet().removeIf(e -> {
                synchronized (e.getValue()) {
                    return e.getValue().isEmpty() || now - e.getValue().peekLast() > WINDOW_MS;
                }
            });
        }
    }
}
