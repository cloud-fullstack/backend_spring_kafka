package com.omero.auth.service;

import com.omero.auth.service.ContactRequestService.ContactRequest;
import jakarta.mail.Session;
import jakarta.mail.internet.MimeMessage;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.mail.javamail.JavaMailSender;

import java.util.concurrent.atomic.AtomicLong;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ContactRequestServiceTest {

    @Mock TurnstileService turnstile;
    @Mock ObjectProvider<JavaMailSender> provider;
    @Mock JavaMailSender sender;

    final AtomicLong now = new AtomicLong(1_000_000L);
    ContactRequestService service;

    @BeforeEach
    void setUp() {
        lenient().when(turnstile.verify(any())).thenReturn(true);
        lenient().when(provider.getIfAvailable()).thenReturn(sender);
        lenient().when(sender.createMimeMessage()).thenAnswer(i -> new MimeMessage((Session) null));
        service = new ContactRequestService(turnstile, provider, "noreply@telemaco.app",
                "commerciale@telemaco.app", now::get);
    }

    private static ContactRequest callback() {
        return new ContactRequest("callback", "real_estate", "IT", "it",
                "cliente@example.com", "+39 333 1234567", null, "tok", "");
    }

    private static ContactRequest email(String msg) {
        return new ContactRequest("email", "studio_documenti", "ES", "es",
                "cliente@example.com", null, msg, "tok", null);
    }

    @Test
    void callbackSendsMailToInboxWithReplyTo() throws Exception {
        service.submit(callback(), "203.0.113.1");

        ArgumentCaptor<MimeMessage> cap = ArgumentCaptor.forClass(MimeMessage.class);
        verify(sender).send(cap.capture());
        MimeMessage m = cap.getValue();
        assertEquals("commerciale@telemaco.app", m.getAllRecipients()[0].toString());
        assertEquals("cliente@example.com", m.getReplyTo()[0].toString());
        assertTrue(m.getSubject().contains("Agenzia immobiliare"));
        String body = (String) m.getContent();
        assertTrue(body.contains("+39 333 1234567"));
    }

    @Test
    void emailRequestIncludesMessage() throws Exception {
        service.submit(email("Vorrei caricare contratti e polizze per i clienti"), "203.0.113.2");

        ArgumentCaptor<MimeMessage> cap = ArgumentCaptor.forClass(MimeMessage.class);
        verify(sender).send(cap.capture());
        assertTrue(((String) cap.getValue().getContent()).contains("contratti e polizze"));
    }

    @Test
    void honeypotSendsNothingAndDoesNotFail() {
        ContactRequest bot = new ContactRequest("callback", "real_estate", "IT", "it",
                "a@example.com", "+39 333 1234567", null, "tok", "http://spam.example");
        service.submit(bot, "203.0.113.3");
        verify(sender, never()).send(any(MimeMessage.class));
    }

    @Test
    void failedTurnstileIsRejected() {
        when(turnstile.verify(any())).thenReturn(false);
        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
                () -> service.submit(callback(), "203.0.113.4"));
        assertEquals("Security verification failed", ex.getMessage());
        verify(sender, never()).send(any(MimeMessage.class));
    }

    @Test
    void invalidFieldsAreRejected() {
        assertThrows(IllegalArgumentException.class, () -> service.submit(
                new ContactRequest("callback", "hacker", "IT", "it", "a@example.com", "+39 333 1234567", null, "t", ""), "ip"));
        assertThrows(IllegalArgumentException.class, () -> service.submit(
                new ContactRequest("callback", "real_estate", "IT", "it", "not-an-email", "+39 333 1234567", null, "t", ""), "ip"));
        assertThrows(IllegalArgumentException.class, () -> service.submit(email("corto"), "ip"));
        verify(sender, never()).send(any(MimeMessage.class));
    }

    @Test
    void invalidPhoneIsRejected() {
        assertThrows(IllegalArgumentException.class, () -> service.submit(
                new ContactRequest("callback", "real_estate", "IT", "it", "a@example.com", "abc", null, "t", ""), "ip"));
        assertThrows(IllegalArgumentException.class, () -> service.submit(
                new ContactRequest("callback", "real_estate", "IT", "it", "a@example.com", "123", null, "t", ""), "ip"));
        verify(sender, never()).send(any(MimeMessage.class));
    }

    @Test
    void sameEmailIsLimitedPerHour() {
        for (int i = 0; i < ContactRequestService.EMAIL_LIMIT; i++) {
            ContactRequest r = new ContactRequest("callback", "real_estate", "IT", "it",
                    "same@example.com", "+39 333 1234567", null, "t", "");
            service.submit(r, "198.51.100." + (20 + i));
        }
        ContactRequest extra = new ContactRequest("callback", "real_estate", "IT", "it",
                "same@example.com", "+39 333 1234567", null, "t", "");
        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
                () -> service.submit(extra, "198.51.100.40"));
        assertEquals("Too many attempts", ex.getMessage());
    }

    @Test
    void emailWithNewlineCannotInjectHeaders() {
        ContactRequest evil = new ContactRequest("callback", "real_estate", "IT", "it",
                "a@example.com\r\nBcc: victim@example.com", "+39 333 1234567", null, "t", "");
        assertThrows(IllegalArgumentException.class, () -> service.submit(evil, "ip"));
        verify(sender, never()).send(any(MimeMessage.class));
    }

    @Test
    void ipIsLimitedPerHourThenFreed() {
        for (int i = 0; i < ContactRequestService.IP_LIMIT; i++) {
            ContactRequest r = new ContactRequest("callback", "real_estate", "IT", "it",
                    "u" + i + "@example.com", "+39 333 1234567", null, "t", "");
            service.submit(r, "198.51.100.9");
        }
        ContactRequest extra = new ContactRequest("callback", "real_estate", "IT", "it",
                "extra@example.com", "+39 333 1234567", null, "t", "");
        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
                () -> service.submit(extra, "198.51.100.9"));
        assertEquals("Too many attempts", ex.getMessage());

        now.addAndGet(ContactRequestService.WINDOW_MS + 1);
        assertDoesNotThrow(() -> service.submit(extra, "198.51.100.9"));
    }

    @Test
    void smtpFailureOrMissingSenderIsServiceUnavailable() {
        doThrow(new RuntimeException("smtp down")).when(sender).send(any(MimeMessage.class));
        assertThrows(IllegalStateException.class, () -> service.submit(callback(), "203.0.113.50"));
    }
}
