package com.omero.auth.service;

import com.omero.auth.dto.RegisterRequest;
import com.omero.auth.entity.User;
import com.omero.auth.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import jakarta.mail.Session;
import jakarta.mail.internet.MimeMessage;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.mail.javamail.JavaMailSender;

import java.util.Properties;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class RegistrationOtpServiceTest {

    @Mock UserRepository userRepository;
    @Mock RegistrationService registrationService;
    @Mock TurnstileService turnstileService;
    @Mock ObjectProvider<JavaMailSender> mailSender;
    @Mock JavaMailSender sender;

    RegistrationOtpService service;

    @BeforeEach
    void setUp() {
        lenient().when(mailSender.getIfAvailable()).thenReturn(sender);
        lenient().when(sender.createMimeMessage())
                .thenAnswer(inv -> new MimeMessage(Session.getInstance(new Properties())));
        lenient().when(turnstileService.verify(any())).thenReturn(true);
        service = new RegistrationOtpService(
                userRepository, registrationService, turnstileService, mailSender,
                // app.mail-from, SPRING_MAIL_FROM, SMTP_FROM
                "noreply@example.com", "", "",
                // spring.mail.password, SMTP_PASSWORD, SPRING_MAIL_PASSWORD
                "smtp-secret", "", "",
                // frontend-base-url, ttl-minutes
                "https://omero.dev", 10);
    }

    private RegisterRequest base() {
        return RegisterRequest.builder()
                .email("  New@Example.com ")
                .password("secret1")
                .confirmPassword("secret1")
                .vertical("hospitality")
                .country("IT")
                .dpaAccepted(true)
                .build();
    }

    @Test
    void startSendsCodeAndVerifyCreatesUser() throws Exception {
        when(userRepository.existsByEmailIgnoreCase("new@example.com")).thenReturn(false);
        User user = new User();
        user.setId(UUID.randomUUID());
        when(registrationService.registerCustomer(any())).thenReturn(new RegistrationService.Result(user, null));

        service.start(base());
        String code = capturedCode();
        RegistrationService.Result result = service.verify("new@example.com", code);

        assertEquals(user.getId(), result.user().getId());
        verify(registrationService).registerCustomer(any());
        verify(sender, times(2)).send(any(MimeMessage.class));
    }

    @Test
    void otpMailIsHtmlWithItalianCopy() throws Exception {
        when(userRepository.existsByEmailIgnoreCase("new@example.com")).thenReturn(false);
        service.start(base());
        ArgumentCaptor<MimeMessage> cap = ArgumentCaptor.forClass(MimeMessage.class);
        verify(sender).send(cap.capture());
        String html = String.valueOf(cap.getValue().getContent());
        assertTrue(html.contains("Il tuo codice di accesso"));
        assertTrue(html.contains("telemaco.app") || html.contains("omero.dev"));
        assertTrue(html.contains("#2563eb"));
        assertFalse(html.contains("552556"));
    }

    @Test
    void welcomeMailFailureDoesNotFailRegistration() throws Exception {
        when(userRepository.existsByEmailIgnoreCase("new@example.com")).thenReturn(false);
        User user = new User();
        user.setId(UUID.randomUUID());
        when(registrationService.registerCustomer(any())).thenReturn(new RegistrationService.Result(user, null));
        AtomicInteger n = new AtomicInteger();
        when(sender.createMimeMessage()).thenAnswer(inv -> {
            if (n.getAndIncrement() >= 1) {
                throw new RuntimeException("smtp");
            }
            return new MimeMessage(Session.getInstance(new Properties()));
        });

        service.start(base());
        String code = capturedCode();
        RegistrationService.Result result = service.verify("new@example.com", code);

        assertEquals(user.getId(), result.user().getId());
    }

    @Test
    void wrongCodeDoesNotCreateUser() {
        when(userRepository.existsByEmailIgnoreCase("new@example.com")).thenReturn(false);
        service.start(base());
        assertThrows(IllegalArgumentException.class, () -> service.verify("new@example.com", "000000"));
        verify(registrationService, never()).registerCustomer(any());
    }

    @Test
    void existingEmailDoesNotStart() {
        when(userRepository.existsByEmailIgnoreCase("new@example.com")).thenReturn(true);
        assertThrows(IllegalArgumentException.class, () -> service.start(base()));
        verify(sender, never()).send(any(MimeMessage.class));
    }

    @Test
    void passwordMismatchDoesNotStart() {
        RegisterRequest req = base();
        req.setConfirmPassword("other");
        assertThrows(IllegalArgumentException.class, () -> service.start(req));
        verify(sender, never()).send(any(MimeMessage.class));
    }

    @Test
    void turnstileFailureDoesNotStart() {
        when(turnstileService.verify(any())).thenReturn(false);
        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class, () -> service.start(base()));
        assertEquals("Security verification failed", ex.getMessage());
        verify(sender, never()).send(any(MimeMessage.class));
    }

    private String capturedCode() throws Exception {
        ArgumentCaptor<MimeMessage> cap = ArgumentCaptor.forClass(MimeMessage.class);
        verify(sender).send(cap.capture());
        String html = String.valueOf(cap.getValue().getContent());
        Matcher m = Pattern.compile(">(\\d{6})<").matcher(html);
        if (!m.find()) {
            m = Pattern.compile("(\\d{6})").matcher(html);
            assertTrue(m.find());
            return m.group(1);
        }
        return m.group(1);
    }
}
