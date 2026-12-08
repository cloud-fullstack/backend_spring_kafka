package com.omero.auth.service;

import com.omero.auth.entity.User;
import com.omero.auth.repository.UserRepository;
import jakarta.mail.internet.MimeMessage;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.time.OffsetDateTime;
import java.util.HexFormat;
import java.util.Locale;

@Service
public class PasswordResetService {

    private static final Logger log = LoggerFactory.getLogger(PasswordResetService.class);
    private static final SecureRandom RNG = new SecureRandom();

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final ObjectProvider<JavaMailSender> mailSender;
    private final String frontendBase;
    private final String mailFrom;
    private final String smtpPassword;
    private final int ttlMinutes;

    public PasswordResetService(
            UserRepository userRepository,
            PasswordEncoder passwordEncoder,
            ObjectProvider<JavaMailSender> mailSender,
            @Value("${app.frontend-base-url:https://telemaco.app}") String frontendBase,
            @Value("${app.mail-from:}") String mailFrom,
            @Value("${SPRING_MAIL_FROM:}") String springMailFrom,
            @Value("${SMTP_FROM:}") String smtpFrom,
            @Value("${spring.mail.password:}") String springMailPassword,
            @Value("${SMTP_PASSWORD:}") String smtpPasswordEnv,
            @Value("${SPRING_MAIL_PASSWORD:}") String springMailPasswordEnv,
            @Value("${app.password-reset-ttl-minutes:30}") int ttlMinutes) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.mailSender = mailSender;
        String base = frontendBase == null ? "https://telemaco.app" : frontendBase.trim();
        this.frontendBase = base.endsWith("/") ? base.substring(0, base.length() - 1) : base;
        this.mailFrom = withDisplayName(firstNonBlank(mailFrom, smtpFrom, springMailFrom));
        this.smtpPassword = firstNonBlank(smtpPasswordEnv, springMailPassword, springMailPasswordEnv);
        this.ttlMinutes = ttlMinutes;
    }

    @Transactional
    public void forgot(String rawEmail) {
        if (rawEmail == null || rawEmail.isBlank()) {
            return;
        }
        userRepository.findByEmailIgnoreCase(rawEmail.trim().toLowerCase(Locale.ROOT)).ifPresent(user -> {
            byte[] bytes = new byte[32];
            RNG.nextBytes(bytes);
            String token = HexFormat.of().formatHex(bytes);
            user.setResetToken(token);
            user.setResetTokenExpires(OffsetDateTime.now().plusMinutes(ttlMinutes));
            userRepository.save(user);
            sendMail(user.getEmail(), token);
        });
    }

    @Transactional
    public void reset(String token, String password) {
        if (token == null || token.isBlank() || password == null || password.length() < 10) {
            throw new IllegalArgumentException("Invalid request");
        }
        User user = userRepository.findByResetToken(token)
                .orElseThrow(() -> new IllegalArgumentException("Invalid request"));
        if (user.getResetTokenExpires() == null || user.getResetTokenExpires().isBefore(OffsetDateTime.now())) {
            throw new IllegalArgumentException("Invalid request");
        }
        user.setPasswordHash(passwordEncoder.encode(password));
        user.setResetToken(null);
        user.setResetTokenExpires(null);
        userRepository.save(user);
    }

    private void sendMail(String to, String token) {
        JavaMailSender sender = mailSender.getIfAvailable();
        if (sender == null || mailFrom.isBlank() || smtpPassword.isBlank()) {
            log.warn(
                    "SMTP not configured; password reset mail not sent (sender={} fromBlank={} passBlank={})",
                    sender == null,
                    mailFrom.isBlank(),
                    smtpPassword.isBlank());
            return;
        }
        String link = frontendBase + "/reset-password?token=" + token;
        try {
            MimeMessage mime = sender.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(mime, StandardCharsets.UTF_8.name());
            helper.setFrom(mailFrom);
            helper.setTo(to);
            helper.setSubject("Telemaco — reimposta la password");
            helper.setText(htmlBody(link), true);
            sender.send(mime);
        } catch (Exception e) {
            log.warn("Password reset mail failed: {} — {}", e.getClass().getSimpleName(), e.getMessage());
        }
    }

    private String htmlBody(String link) {
        String minutes = String.valueOf(ttlMinutes);
        return """
                <html><body style="font-family:sans-serif;color:#0f1e2e">
                <p>Hai chiesto di reimpostare la password di Telemaco.</p>
                <p><a href="%s">Reimposta la password</a></p>
                <p>Il link scade tra %s minuti. Se non hai fatto tu la richiesta, ignora questa email.</p>
                <p>You asked to reset your Telemaco password. The link expires in %s minutes.</p>
                </body></html>
                """.formatted(link, minutes, minutes);
    }

    private static String withDisplayName(String from) {
        if (from == null || from.isBlank()) {
            return "";
        }
        String trimmed = from.trim();
        if (trimmed.indexOf('<') >= 0) {
            return trimmed;
        }
        return "Telemaco <" + trimmed + ">";
    }

    private static String firstNonBlank(String... values) {
        if (values == null) {
            return "";
        }
        for (String value : values) {
            if (value != null && !value.isBlank()) {
                return value.trim();
            }
        }
        return "";
    }
}
