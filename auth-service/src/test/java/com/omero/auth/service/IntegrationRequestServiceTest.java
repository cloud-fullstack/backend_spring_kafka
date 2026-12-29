package com.omero.auth.service;

import com.omero.auth.entity.IntegrationRequest;
import com.omero.auth.entity.User;
import com.omero.auth.repository.IntegrationRequestRepository;
import com.omero.auth.repository.UserRepository;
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

import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class IntegrationRequestServiceTest {

    @Mock IntegrationRequestRepository rows;
    @Mock UserRepository users;
    @Mock ObjectProvider<JavaMailSender> provider;
    @Mock JavaMailSender sender;

    IntegrationRequestService service;
    UUID userId;
    UUID tenantId;
    User user;

    @BeforeEach
    void setUp() {
        service = new IntegrationRequestService(
                rows, users, provider, "noreply@telemaco.app", "", "business@telemaco.app");
        userId = UUID.randomUUID();
        tenantId = UUID.randomUUID();
        user = new User();
        user.setId(userId);
        user.setTenantId(tenantId);
        user.setEmail("shop@example.com");
        user.setBusinessName("Shop");
    }

    @Test
    void dashboardPersistsAndMailsBusinessInbox() throws Exception {
        when(users.findById(userId)).thenReturn(Optional.of(user));
        when(rows.existsByTenantIdAndKindAndPlatform(tenantId, "catalog_in_chat", "shopify")).thenReturn(false);
        when(rows.saveAndFlush(any(IntegrationRequest.class))).thenAnswer(inv -> inv.getArgument(0));
        when(provider.getIfAvailable()).thenReturn(sender);
        when(sender.createMimeMessage()).thenAnswer(i -> new MimeMessage((Session) null));

        service.fromDashboard(userId, new IntegrationRequestService.Body(
                "catalog_in_chat", "ecommerce", null, "shopify", "API docs"));

        ArgumentCaptor<IntegrationRequest> row = ArgumentCaptor.forClass(IntegrationRequest.class);
        verify(rows).saveAndFlush(row.capture());
        assertEquals("catalog_in_chat", row.getValue().getKind());
        assertEquals("shopify", row.getValue().getPlatform());
        assertEquals("dashboard", row.getValue().getSource());
        assertNotNull(row.getValue().getEraseAfter());

        ArgumentCaptor<MimeMessage> mail = ArgumentCaptor.forClass(MimeMessage.class);
        verify(sender).send(mail.capture());
        assertEquals("business@telemaco.app", mail.getValue().getAllRecipients()[0].toString());
        assertTrue(mail.getValue().getSubject().contains("shopify"));
    }

    @Test
    void dashboard503WhenNeitherStoreNorMail() {
        when(users.findById(userId)).thenReturn(Optional.of(user));
        when(rows.existsByTenantIdAndKindAndPlatform(any(), any(), any())).thenReturn(false);
        when(rows.saveAndFlush(any())).thenThrow(new RuntimeException("down"));
        when(provider.getIfAvailable()).thenReturn(null);

        assertThrows(IllegalStateException.class, () -> service.fromDashboard(
                userId, new IntegrationRequestService.Body("integration", "hospitality", "calendar", null, null)));
    }

    @Test
    void signupHookOnlyForInChatKnownShop() {
        when(rows.existsByTenantIdAndKindAndPlatform(tenantId, "catalog_in_chat", "woocommerce")).thenReturn(false);
        when(rows.saveAndFlush(any(IntegrationRequest.class))).thenAnswer(inv -> inv.getArgument(0));
        when(provider.getIfAvailable()).thenReturn(null);

        service.maybeFromSignup(tenantId, userId, "a@b.c", "Ed", "publishing", Map.of(
                "purchaseMode", "in_chat", "shopIntegration", "woocommerce"));
        verify(rows).saveAndFlush(any());

        service.maybeFromSignup(tenantId, userId, "a@b.c", "Ed", "publishing", Map.of(
                "purchaseMode", "link", "shopIntegration", "shopify"));
        service.maybeFromSignup(tenantId, userId, "a@b.c", "Ed", "publishing", Map.of(
                "purchaseMode", "in_chat", "shopIntegration", "none"));
        verify(rows).saveAndFlush(any());
    }

    @Test
    void signupHookStoresIntegrationQuestionnaire() {
        when(rows.existsByTenantIdAndKindAndPlatform(tenantId, "integration", "")).thenReturn(false);
        when(rows.saveAndFlush(any(IntegrationRequest.class))).thenAnswer(inv -> inv.getArgument(0));
        when(provider.getIfAvailable()).thenReturn(null);

        service.maybeFromSignup(tenantId, userId, "a@b.c", "Ed", "publishing", Map.of(
                "activationMode", "integration",
                "integrationTarget", "erp",
                "integrationJobs", "read,sync"));
        verify(rows).saveAndFlush(any());
    }

    @Test
    void duplicateIsIdempotent() {
        when(users.findById(userId)).thenReturn(Optional.of(user));
        when(rows.existsByTenantIdAndKindAndPlatform(tenantId, "catalog_link", "")).thenReturn(true);

        service.fromDashboard(userId, new IntegrationRequestService.Body(
                "catalog_link", "ecommerce", null, null, null));
        verify(rows, never()).saveAndFlush(any());
        verify(provider, never()).getIfAvailable();
    }
}
