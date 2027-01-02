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
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.Properties;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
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
    @Mock PasswordEncoder passwordEncoder;

    RegistrationOtpService service;

    @BeforeEach
    void setUp() {
        lenient().when(mailSender.getIfAvailable()).thenReturn(sender);
        lenient().when(sender.createMimeMessage())
                .thenAnswer(inv -> new MimeMessage(Session.getInstance(new Properties())));
        lenient().when(turnstileService.verify(any())).thenReturn(true);
        lenient().when(passwordEncoder.encode(any())).thenReturn(
                "$2a$10$" + "a".repeat(53));
        service = new RegistrationOtpService(
                userRepository, registrationService, turnstileService, passwordEncoder, mailSender,
                "noreply@example.com", "", "",
                "smtp-secret", "", "",
                "https://omero.dev", 10);
    }

    private RegisterRequest base() {
        return RegisterRequest.builder()
                .email("  New@Example.com ")
                .password("secret1")
                .confirmPassword("secret1")
                .vertical("hospitality")
                .country("IT")
                .termsAccepted(true)
                .dpaAccepted(true)
                .build();
    }

    @Test
    void startSendsCodeAndVerifyCreatesUser() throws Exception {
        when(userRepository.existsByEmailIgnoreCase("new@example.com")).thenReturn(false);
        User user = new User();
        user.setId(UUID.randomUUID());
        when(registrationService.registerCustomerWithHash(any(), any(), any()))
                .thenReturn(new RegistrationService.Result(user, null));

        service.start(base());
        String code = capturedCode();
        RegistrationService.Result result = service.verify("new@example.com", code);

        assertEquals(user.getId(), result.user().getId());
        verify(registrationService).registerCustomerWithHash(any(), any(), eq(true));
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
        when(registrationService.registerCustomerWithHash(any(), any(), any()))
                .thenReturn(new RegistrationService.Result(user, null));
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
    void failedRegisterKeepsOtpForRetry() throws Exception {
        when(userRepository.existsByEmailIgnoreCase("new@example.com")).thenReturn(false);
        User user = new User();
        user.setId(UUID.randomUUID());
        when(registrationService.registerCustomerWithHash(any(), any(), any()))
                .thenThrow(new IllegalArgumentException("Contract not published"))
                .thenReturn(new RegistrationService.Result(user, null));
        service.start(base());
        String code = capturedCode();
        assertThrows(IllegalArgumentException.class, () -> service.verify("new@example.com", code));
        RegistrationService.Result result = service.verify("new@example.com", code);
        assertEquals(user.getId(), result.user().getId());
    }

    @Test
    void wrongCodeDoesNotCreateUser() {
        when(userRepository.existsByEmailIgnoreCase("new@example.com")).thenReturn(false);
        service.start(base());
        assertThrows(IllegalArgumentException.class, () -> service.verify("new@example.com", "000000"));
        verify(registrationService, never()).registerCustomerWithHash(any(), any(), any());
    }

    @Test
    void sixthWrongAttemptClearsPending() throws Exception {
        when(userRepository.existsByEmailIgnoreCase("new@example.com")).thenReturn(false);
        service.start(base());
        String code = capturedCode();
        for (int i = 0; i < 5; i++) {
            IllegalArgumentException ex = assertThrows(
                    IllegalArgumentException.class, () -> service.verify("new@example.com", "000000"));
            assertEquals("Invalid code", ex.getMessage());
        }
        IllegalArgumentException tooMany = assertThrows(
                IllegalArgumentException.class, () -> service.verify("new@example.com", "000000"));
        assertEquals("Too many attempts", tooMany.getMessage());
        IllegalArgumentException gone = assertThrows(
                IllegalArgumentException.class, () -> service.verify("new@example.com", code));
        assertEquals("Invalid code", gone.getMessage());
        verify(registrationService, never()).registerCustomerWithHash(any(), any(), any());
    }

    @Test
    void resendDuringCooldownIsRejected() throws Exception {
        when(userRepository.existsByEmailIgnoreCase("new@example.com")).thenReturn(false);
        service.start(base());
        IllegalArgumentException ex = assertThrows(
                IllegalArgumentException.class, () -> service.resend("new@example.com"));
        assertEquals("Invalid request", ex.getMessage());
        verify(sender, times(1)).send(any(MimeMessage.class));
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

    @Test
    void contractPreflightFailureStopsBeforeMail() {
        when(userRepository.existsByEmailIgnoreCase("new@example.com")).thenReturn(false);
        doThrow(new IllegalArgumentException("Contract not published"))
                .when(registrationService).preflight(any());
        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class, () -> service.start(base()));
        assertEquals("Contract not published", ex.getMessage());
        verify(sender, never()).send(any(MimeMessage.class));
    }

    @Test
    void pendingRequestCarriesHashNotPlainPassword() throws Exception {
        when(userRepository.existsByEmailIgnoreCase("new@example.com")).thenReturn(false);
        User user = new User();
        user.setId(UUID.randomUUID());
        when(registrationService.registerCustomerWithHash(any(), any(), any()))
                .thenReturn(new RegistrationService.Result(user, null));
        service.start(base());
        service.verify("new@example.com", capturedCode());
        ArgumentCaptor<RegisterRequest> req = ArgumentCaptor.forClass(RegisterRequest.class);
        verify(registrationService).registerCustomerWithHash(req.capture(), any(), eq(true));
        assertNotEquals("secret1", req.getValue().getPassword());
        assertTrue(req.getValue().getPassword().startsWith("$2"));
        assertEquals(req.getValue().getPassword(), req.getValue().getConfirmPassword());
    }

    @Test
    void evidenceFromStartIsUsedAtVerify() throws Exception {
        when(userRepository.existsByEmailIgnoreCase("new@example.com")).thenReturn(false);
        User user = new User();
        user.setId(UUID.randomUUID());
        when(registrationService.registerCustomerWithHash(any(), any(), any()))
                .thenReturn(new RegistrationService.Result(user, null));
        ContractAcceptanceService.Evidence atStart = new ContractAcceptanceService.Evidence("203.0.113.5", "UA-start");
        ContractAcceptanceService.Evidence atVerify = new ContractAcceptanceService.Evidence("198.51.100.9", "UA-verify");
        service.start(base(), atStart);
        service.verify("new@example.com", capturedCode(), atVerify);
        ArgumentCaptor<ContractAcceptanceService.Evidence> ev =
                ArgumentCaptor.forClass(ContractAcceptanceService.Evidence.class);
        verify(registrationService).registerCustomerWithHash(any(), ev.capture(), eq(true));
        assertEquals(atStart, ev.getValue());
    }

    /** Redis stores Pending as JSON: the evidence must survive the round trip or multi-replica OTP breaks. */
    @Test
    void pendingWithEvidenceSurvivesJsonRoundTrip() throws Exception {
        com.fasterxml.jackson.databind.ObjectMapper om = new com.fasterxml.jackson.databind.ObjectMapper();
        om.findAndRegisterModules();
        RegistrationOtpService.Pending p = new RegistrationOtpService.Pending();
        p.request = base();
        p.otpHash = new byte[] {1, 2, 3};
        p.expires = java.time.Instant.now().plusSeconds(60);
        p.lastSent = java.time.Instant.now();
        p.evidence = new ContractAcceptanceService.Evidence("203.0.113.5", "UA");
        RegistrationOtpService.Pending back = om.readValue(om.writeValueAsString(p), RegistrationOtpService.Pending.class);
        assertEquals(p.evidence, back.evidence);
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
