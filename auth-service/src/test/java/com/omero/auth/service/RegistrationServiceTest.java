package com.omero.auth.service;

import com.omero.auth.dto.RegisterRequest;
import com.omero.auth.entity.Reseller;
import com.omero.auth.entity.Tenant;
import com.omero.auth.entity.User;
import com.omero.auth.repository.BusinessVerticalRepository;
import com.omero.auth.repository.ResellerRepository;
import com.omero.auth.repository.TenantRepository;
import com.omero.auth.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.Optional;
import java.util.UUID;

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
class RegistrationServiceTest {

    @Mock UserRepository userRepository;
    @Mock TenantRepository tenantRepository;
    @Mock ResellerRepository resellerRepository;
    @Mock BusinessVerticalRepository verticalRepository;
    @Mock PasswordEncoder passwordEncoder;
    @Mock ChannelEntitlementClient entitlements;
    @Mock ContractAcceptanceService acceptance;
    @Mock IntegrationRequestService integrations;

    RegistrationService service;

    @BeforeEach
    void setUp() {
        service = new RegistrationService(
                userRepository, tenantRepository, resellerRepository, verticalRepository, passwordEncoder,
                entitlements, 7, acceptance, integrations);
        lenient().when(passwordEncoder.encode(any())).thenReturn("hashed");
        lenient().when(userRepository.save(any(User.class))).thenAnswer(inv -> {
            User u = inv.getArgument(0);
            u.setId(UUID.randomUUID());
            return u;
        });
        lenient().when(tenantRepository.save(any(Tenant.class))).thenAnswer(inv -> {
            Tenant t = inv.getArgument(0);
            t.setId(UUID.randomUUID());
            return t;
        });
        lenient().when(entitlements.catalogProbeSucceeded(any(), any())).thenReturn(false);
    }

    private static java.util.Map<String, String> itContract() {
        return java.util.Map.of(
                "contractCountry", "IT",
                "contractLanguage", "it",
                "contractAccepted", "yes",
                "contractVersion", "1.4");
    }

    private RegisterRequest base() {
        return RegisterRequest.builder()
                .email("doc@example.com")
                .password("secret1234")
                .confirmPassword("secret1234")
                .vertical("medical")
                .companyName("Studio")
                .country("IT")
                .onboardingProfile(itContract())
                .termsAccepted(true)
                .dpaAccepted(true)
                .build();
    }

    @Test
    void registerIgnoresClientPlanAndStaysDemo() {
        when(userRepository.existsByEmailIgnoreCase(any())).thenReturn(false);
        when(verticalRepository.existsByCodeAndActiveTrue("medical")).thenReturn(true);

        RegistrationService.Result result = service.registerCustomer(base());

        assertEquals("demo", result.user().getPlanId());
        ArgumentCaptor<Tenant> cap = ArgumentCaptor.forClass(Tenant.class);
        verify(tenantRepository).save(cap.capture());
        assertEquals("demo", cap.getValue().getStatus());
        assertEquals("medical", cap.getValue().getVertical());
        assertEquals("doctor", cap.getValue().getBusinessType());
        assertNotNull(cap.getValue().getTrialStartedAt());
        assertEquals(7, cap.getValue().getTrialDays());
        assertNotNull(cap.getValue().getTrialReminder3dAt());
        assertNotNull(cap.getValue().getTrialReminder1dAt());
        assertNotNull(cap.getValue().getTrialReminder0dAt());
        verify(entitlements).startTrialConfig(cap.getValue().getId(), "doctor");
    }

    @Test
    void integrationSignupDoesNotStartTrial() {
        when(userRepository.existsByEmailIgnoreCase(any())).thenReturn(false);
        when(verticalRepository.existsByCodeAndActiveTrue("hospitality")).thenReturn(true);
        RegisterRequest req = base();
        req.setVertical("hospitality");
        req.setOnboardingProfile(java.util.Map.of(
                "contractCountry", "IT",
                "contractLanguage", "it",
                "contractAccepted", "yes",
                "contractVersion", "1.4",
                "activationMode", "integration",
                "integrationTarget", "calendar",
                "unitsCount", "t1"));
        service.registerCustomer(req);
        ArgumentCaptor<Tenant> cap = ArgumentCaptor.forClass(Tenant.class);
        verify(tenantRepository).save(cap.capture());
        assertNull(cap.getValue().getTrialStartedAt());
        verify(entitlements, never()).startTrialConfig(any(), any());
    }

    @Test
    void publishingCatalogTrialStartsOnlyAfterSuccessfulProbe() {
        when(userRepository.existsByEmailIgnoreCase(any())).thenReturn(false);
        when(verticalRepository.existsByCodeAndActiveTrue("publishing")).thenReturn(true);
        RegisterRequest req = base();
        req.setVertical("publishing");
        req.setOnboardingProfile(java.util.Map.of(
                "contractCountry", "IT",
                "contractLanguage", "it",
                "contractAccepted", "yes",
                "contractVersion", "1.4",
                "activationMode", "catalog",
                "purchaseMode", "link",
                "catalogTitles", "t1"));
        IllegalArgumentException missing = assertThrows(
                IllegalArgumentException.class, () -> service.registerCustomer(req));
        assertEquals("Repeat catalog test", missing.getMessage());
        verify(tenantRepository, never()).save(any());

        req.setOnboardingProfile(java.util.Map.of(
                "contractCountry", "IT",
                "contractLanguage", "it",
                "contractAccepted", "yes",
                "contractVersion", "1.4",
                "activationMode", "catalog",
                "purchaseMode", "link",
                "catalogTitles", "t1",
                "scrapeVerdict", "riuscito"));
        IllegalArgumentException spoof = assertThrows(
                IllegalArgumentException.class, () -> service.registerCustomer(req));
        assertEquals("Repeat catalog test", spoof.getMessage());
        verify(entitlements, never()).startTrialConfig(any(), any());

        String jobId = "aaaaaaaa-bbbb-4ccc-8ddd-eeeeeeeeeeee";
        when(entitlements.catalogProbeSucceeded(eq(jobId), any())).thenReturn(true);
        req.setOnboardingProfile(java.util.Map.of(
                "contractCountry", "IT",
                "contractLanguage", "it",
                "contractAccepted", "yes",
                "contractVersion", "1.4",
                "activationMode", "catalog",
                "purchaseMode", "link",
                "catalogTitles", "t1",
                "catalogUrl", "https://editore.example/catalogo",
                "scrapeVerdict", "riuscito",
                "scrapeJobId", jobId));
        service.registerCustomer(req);
        ArgumentCaptor<Tenant> cap = ArgumentCaptor.forClass(Tenant.class);
        verify(tenantRepository).save(cap.capture());
        assertNotNull(cap.getValue().getTrialStartedAt());
        assertEquals(Boolean.TRUE, cap.getValue().getTrialConfigPending());
        verify(entitlements).startTrialConfig(any(), eq("publishing"));
    }

    @Test
    void preflightRejectsCatalogWithoutLiveJob() {
        when(verticalRepository.existsByCodeAndActiveTrue("publishing")).thenReturn(true);
        RegisterRequest req = base();
        req.setVertical("publishing");
        req.setOnboardingProfile(java.util.Map.of(
                "contractCountry", "IT",
                "contractLanguage", "it",
                "contractAccepted", "yes",
                "contractVersion", "1.4",
                "activationMode", "catalog",
                "purchaseMode", "link",
                "catalogTitles", "t1",
                "scrapeVerdict", "riuscito"));
        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class, () -> service.preflight(req));
        assertEquals("Repeat catalog test", ex.getMessage());
    }

    @Test
    void hyphenatedVehicleRentalMapsToVerticalAndBusinessType() {
        when(userRepository.existsByEmailIgnoreCase(any())).thenReturn(false);
        when(verticalRepository.existsByCodeAndActiveTrue("vehicle_rental")).thenReturn(true);

        RegisterRequest req = base();
        req.setVertical("vehicle-rental");
        service.registerCustomer(req);

        ArgumentCaptor<Tenant> cap = ArgumentCaptor.forClass(Tenant.class);
        verify(tenantRepository).save(cap.capture());
        assertEquals("vehicle_rental", cap.getValue().getVertical());
        assertEquals("vehicle", cap.getValue().getBusinessType());
    }

    @Test
    void accountantMapsToLegalVerticalAndLawyerHandler() {
        when(userRepository.existsByEmailIgnoreCase(any())).thenReturn(false);
        when(verticalRepository.existsByCodeAndActiveTrue("legal")).thenReturn(true);

        RegisterRequest req = base();
        req.setVertical("accountant");
        service.registerCustomer(req);

        ArgumentCaptor<Tenant> cap = ArgumentCaptor.forClass(Tenant.class);
        verify(tenantRepository).save(cap.capture());
        assertEquals("legal", cap.getValue().getVertical());
        assertEquals("lawyer", cap.getValue().getBusinessType());
    }

    @Test
    void accountingKeepsAccountingVerticalAndLawyerHandler() {
        when(userRepository.existsByEmailIgnoreCase(any())).thenReturn(false);
        when(verticalRepository.existsByCodeAndActiveTrue("accounting")).thenReturn(true);

        RegisterRequest req = base();
        req.setVertical("accounting");
        service.registerCustomer(req);

        ArgumentCaptor<Tenant> cap = ArgumentCaptor.forClass(Tenant.class);
        verify(tenantRepository).save(cap.capture());
        assertEquals("accounting", cap.getValue().getVertical());
        assertEquals("lawyer", cap.getValue().getBusinessType());
    }

    @Test
    void validReferralSetsResellerId() {
        when(userRepository.existsByEmailIgnoreCase(any())).thenReturn(false);
        when(verticalRepository.existsByCodeAndActiveTrue("medical")).thenReturn(true);
        Reseller reseller = new Reseller();
        reseller.setId(UUID.randomUUID());
        when(resellerRepository.findByReferralCodeAndStatus("PARTNERAB12", "active"))
                .thenReturn(Optional.of(reseller));

        RegisterRequest req = base();
        req.setReferralCode("PARTNERAB12");
        service.registerCustomer(req);

        ArgumentCaptor<Tenant> cap = ArgumentCaptor.forClass(Tenant.class);
        verify(tenantRepository).save(cap.capture());
        assertEquals(reseller.getId(), cap.getValue().getResellerId());
        assertNotNull(cap.getValue().getResellerAttributedAt());
    }

    @Test
    void unknownReferralStillRegisters() {
        when(userRepository.existsByEmailIgnoreCase(any())).thenReturn(false);
        when(verticalRepository.existsByCodeAndActiveTrue("medical")).thenReturn(true);
        when(resellerRepository.findByReferralCodeAndStatus("PARTNERZZ99", "active"))
                .thenReturn(Optional.empty());

        RegisterRequest req = base();
        req.setReferralCode("PARTNERZZ99");
        RegistrationService.Result result = service.registerCustomer(req);

        assertNotNull(result.user().getId());
        ArgumentCaptor<Tenant> cap = ArgumentCaptor.forClass(Tenant.class);
        verify(tenantRepository).save(cap.capture());
        assertNull(cap.getValue().getResellerId());
    }

    /** Cliente diretto: minimo 6 caratteri. Il wizard partner richiede 10; sono regole distinte. */
    @Test
    void sixCharPasswordIsAccepted() {
        when(userRepository.existsByEmailIgnoreCase(any())).thenReturn(false);
        when(verticalRepository.existsByCodeAndActiveTrue("medical")).thenReturn(true);
        RegisterRequest req = base();
        req.setPassword("secret");
        req.setConfirmPassword("secret");
        assertNotNull(service.registerCustomer(req).user());
    }

    @Test
    void registerCustomerWithHashRejectsShortMismatchOrNonBcrypt() {
        ContractAcceptanceService.Evidence ev = new ContractAcceptanceService.Evidence("127.0.0.1", "JUnit");
        RegisterRequest tooShort = base();
        tooShort.setPassword("$2a$10$short");
        tooShort.setConfirmPassword("$2a$10$short");
        assertThrows(IllegalArgumentException.class, () -> service.registerCustomerWithHash(tooShort, ev));

        String hash = "$2a$10$" + "A".repeat(53);
        RegisterRequest mismatch = base();
        mismatch.setPassword(hash);
        mismatch.setConfirmPassword(hash + "x");
        assertThrows(IllegalArgumentException.class, () -> service.registerCustomerWithHash(mismatch, ev));

        RegisterRequest notBcrypt = base();
        notBcrypt.setPassword("x".repeat(60));
        notBcrypt.setConfirmPassword("x".repeat(60));
        assertThrows(IllegalArgumentException.class, () -> service.registerCustomerWithHash(notBcrypt, ev));

        verify(userRepository, never()).save(any());
        verify(tenantRepository, never()).save(any());
        verify(passwordEncoder, never()).encode(any());
    }

    @Test
    void registerCustomerWithHashStoresHashWithoutEncoding() {
        when(userRepository.existsByEmailIgnoreCase(any())).thenReturn(false);
        when(verticalRepository.existsByCodeAndActiveTrue("medical")).thenReturn(true);
        String hash = "$2a$10$" + "A".repeat(53);
        RegisterRequest req = base();
        req.setPassword(hash);
        req.setConfirmPassword(hash);

        RegistrationService.Result result = service.registerCustomerWithHash(
                req, new ContractAcceptanceService.Evidence("127.0.0.1", "JUnit"));

        assertEquals(hash, result.user().getPasswordHash());
        verify(passwordEncoder, never()).encode(any());
        verify(acceptance).record(any(), any(), any(), any(), any(), any());
    }

    @Test
    void registerCustomerWithoutAcceptedOrPublishedContractDoesNotSave() {
        lenient().when(verticalRepository.existsByCodeAndActiveTrue("medical")).thenReturn(true);

        RegisterRequest notAccepted = base();
        notAccepted.setOnboardingProfile(java.util.Map.of(
                "contractCountry", "IT",
                "contractLanguage", "it",
                "contractVersion", "1.4"));
        assertThrows(IllegalArgumentException.class, () -> service.registerCustomer(notAccepted));
        verify(userRepository, never()).save(any());
        verify(tenantRepository, never()).save(any());
        verify(acceptance, never()).record(any(), any(), any(), any(), any(), any());

        doThrow(new IllegalArgumentException("Contract not published"))
                .when(acceptance).requirePublished(any(), any());
        assertThrows(IllegalArgumentException.class, () -> service.registerCustomer(base()));
        verify(userRepository, never()).save(any());
        verify(tenantRepository, never()).save(any());
    }

    @Test
    void passwordMismatchDoesNotCreateUser() {
        RegisterRequest req = base();
        req.setConfirmPassword("other");
        assertThrows(IllegalArgumentException.class, () -> service.registerCustomer(req));
        verify(userRepository, never()).save(any());
        verify(tenantRepository, never()).save(any());
    }

    @Test
    void existingEmailDoesNotCreateUser() {
        when(verticalRepository.existsByCodeAndActiveTrue("medical")).thenReturn(true);
        when(userRepository.existsByEmailIgnoreCase("doc@example.com")).thenReturn(true);
        assertThrows(IllegalArgumentException.class, () -> service.registerCustomer(base()));
        verify(userRepository, never()).save(any());
        verify(tenantRepository, never()).save(any());
    }

    @Test
    void emailIsNormalizedOnce() {
        when(userRepository.existsByEmailIgnoreCase("doc@example.com")).thenReturn(false);
        when(verticalRepository.existsByCodeAndActiveTrue("medical")).thenReturn(true);

        RegisterRequest req = base();
        req.setEmail("  Doc@Example.COM ");
        RegistrationService.Result result = service.registerCustomer(req);

        assertEquals("doc@example.com", result.user().getEmail());
        ArgumentCaptor<Tenant> cap = ArgumentCaptor.forClass(Tenant.class);
        verify(tenantRepository).save(cap.capture());
        assertEquals("doc@example.com", cap.getValue().getEmail());
        verify(userRepository).existsByEmailIgnoreCase("doc@example.com");
    }

    @Test
    void completeProfileSetsVerticalOnTenant() {
        UUID userId = UUID.randomUUID();
        UUID tenantId = UUID.randomUUID();
        User user = new User();
        user.setId(userId);
        user.setTenantId(tenantId);
        Tenant tenant = new Tenant();
        tenant.setId(tenantId);
        when(userRepository.findById(userId)).thenReturn(Optional.of(user));
        when(tenantRepository.findById(tenantId)).thenReturn(Optional.of(tenant));
        when(verticalRepository.existsByCodeAndActiveTrue("vehicle_rental")).thenReturn(true);

        service.completeProfile(userId, "vehicle_rental", "Noleggio", null, itContract());

        assertEquals("vehicle_rental", tenant.getVertical());
        assertEquals("vehicle", tenant.getBusinessType());
        assertEquals("Noleggio", tenant.getCompanyName());
        verify(tenantRepository).save(tenant);
        verify(entitlements).startTrialConfig(tenantId, "vehicle");
    }

    @Test
    void completeProfileNormalizesHyphenatedVehicleRental() {
        UUID userId = UUID.randomUUID();
        UUID tenantId = UUID.randomUUID();
        User user = new User();
        user.setId(userId);
        user.setTenantId(tenantId);
        Tenant tenant = new Tenant();
        tenant.setId(tenantId);
        when(userRepository.findById(userId)).thenReturn(Optional.of(user));
        when(tenantRepository.findById(tenantId)).thenReturn(Optional.of(tenant));
        when(verticalRepository.existsByCodeAndActiveTrue("vehicle_rental")).thenReturn(true);

        service.completeProfile(userId, "vehicle-rental", "Noleggio", null, itContract());

        assertEquals("vehicle_rental", tenant.getVertical());
        assertEquals("vehicle", tenant.getBusinessType());
    }

    @Test
    void completeProfileRejectsWhenVerticalAlreadySet() {
        UUID userId = UUID.randomUUID();
        UUID tenantId = UUID.randomUUID();
        User user = new User();
        user.setId(userId);
        user.setTenantId(tenantId);
        Tenant tenant = new Tenant();
        tenant.setId(tenantId);
        tenant.setVertical("hospitality");
        when(userRepository.findById(userId)).thenReturn(Optional.of(user));
        when(tenantRepository.findById(tenantId)).thenReturn(Optional.of(tenant));
        lenient().when(verticalRepository.existsByCodeAndActiveTrue("vehicle_rental")).thenReturn(true);

        assertThrows(IllegalArgumentException.class, () ->
                service.completeProfile(userId, "vehicle_rental", "Noleggio", null, itContract()));
        verify(entitlements, never()).startTrialConfig(any(), any());
    }

    @Test
    void registerCustomerHashesPlainPassword() {
        when(userRepository.existsByEmailIgnoreCase(any())).thenReturn(false);
        when(verticalRepository.existsByCodeAndActiveTrue("medical")).thenReturn(true);

        RegistrationService.Result result = service.registerCustomer(base());

        assertEquals("hashed", result.user().getPasswordHash());
        verify(passwordEncoder).encode("secret1234");
    }

    @Test
    void countryMustMatchContractCountry() {
        lenient().when(verticalRepository.existsByCodeAndActiveTrue("medical")).thenReturn(true);
        RegisterRequest req = base();
        req.setCountry("ES");
        assertThrows(IllegalArgumentException.class, () -> service.registerCustomer(req));
        verify(userRepository, never()).save(any());
        verify(tenantRepository, never()).save(any());
    }

    @Test
    void outdatedContractVersionIsRejected() {
        lenient().when(verticalRepository.existsByCodeAndActiveTrue("medical")).thenReturn(true);
        RegisterRequest req = base();
        req.setOnboardingProfile(java.util.Map.of(
                "contractCountry", "IT",
                "contractLanguage", "it",
                "contractAccepted", "yes",
                "contractVersion", "1.3"));
        assertThrows(IllegalArgumentException.class, () -> service.registerCustomer(req));
        verify(userRepository, never()).save(any());
        verify(tenantRepository, never()).save(any());
    }

    @Test
    void preflightChecksContractWithoutSavingAnything() {
        lenient().when(verticalRepository.existsByCodeAndActiveTrue("medical")).thenReturn(true);

        service.preflight(base());

        verify(acceptance).requirePublished("it", "IT");
        verify(userRepository, never()).save(any());
        verify(tenantRepository, never()).save(any());

        doThrow(new IllegalArgumentException("Contract not published"))
                .when(acceptance).requirePublished(any(), any());
        assertThrows(IllegalArgumentException.class, () -> service.preflight(base()));
    }

    @Test
    void registrationAcceptanceIsRecordedWithEvidence() {
        when(userRepository.existsByEmailIgnoreCase(any())).thenReturn(false);
        when(verticalRepository.existsByCodeAndActiveTrue("medical")).thenReturn(true);
        ContractAcceptanceService.Evidence ev = new ContractAcceptanceService.Evidence("203.0.113.5", "UA");

        service.registerCustomer(base(), ev);

        verify(acceptance).record(any(), any(), eq("it"), eq("IT"), eq("registration"), eq(ev));
    }

    @Test
    void completeProfileRecordsSocialSignupAcceptance() {
        UUID userId = UUID.randomUUID();
        UUID tenantId = UUID.randomUUID();
        User user = new User();
        user.setId(userId);
        user.setTenantId(tenantId);
        Tenant tenant = new Tenant();
        tenant.setId(tenantId);
        when(userRepository.findById(userId)).thenReturn(Optional.of(user));
        when(tenantRepository.findById(tenantId)).thenReturn(Optional.of(tenant));
        when(verticalRepository.existsByCodeAndActiveTrue("vehicle_rental")).thenReturn(true);
        ContractAcceptanceService.Evidence ev = new ContractAcceptanceService.Evidence("203.0.113.5", "UA");

        service.completeProfile(userId, "vehicle_rental", "Noleggio", null, itContract(), ev);

        verify(acceptance).record(eq(tenantId), eq(userId), eq("it"), eq("IT"), eq("social_signup"), eq(ev));
        assertEquals("IT", tenant.getCountry());
        assertEquals("it", tenant.getContractLanguage());
    }

    @Test
    void completeProfileWithoutAcceptedContractDoesNotStartTrial() {
        UUID userId = UUID.randomUUID();
        UUID tenantId = UUID.randomUUID();
        User user = new User();
        user.setId(userId);
        user.setTenantId(tenantId);
        Tenant tenant = new Tenant();
        tenant.setId(tenantId);
        lenient().when(userRepository.findById(userId)).thenReturn(Optional.of(user));
        lenient().when(tenantRepository.findById(tenantId)).thenReturn(Optional.of(tenant));
        lenient().when(verticalRepository.existsByCodeAndActiveTrue("vehicle_rental")).thenReturn(true);

        assertThrows(IllegalArgumentException.class, () -> service.completeProfile(
                userId, "vehicle_rental", "Noleggio", null,
                java.util.Map.of("contractCountry", "IT", "contractLanguage", "it", "contractVersion", "1.4")));

        verify(tenantRepository, never()).save(any());
        verify(acceptance, never()).record(any(), any(), any(), any(), any(), any());
        verify(entitlements, never()).startTrialConfig(any(), any());
    }

    @Test
    void inChatKnownShopEnqueuesIntegrationAfterSave() {
        when(userRepository.existsByEmailIgnoreCase(any())).thenReturn(false);
        when(verticalRepository.existsByCodeAndActiveTrue("ecommerce")).thenReturn(true);
        RegisterRequest req = base();
        req.setVertical("ecommerce");
        req.setOnboardingProfile(java.util.Map.ofEntries(
                java.util.Map.entry("contractCountry", "IT"),
                java.util.Map.entry("contractLanguage", "it"),
                java.util.Map.entry("contractAccepted", "yes"),
                java.util.Map.entry("contractVersion", "1.4"),
                java.util.Map.entry("activationMode", "catalog"),
                java.util.Map.entry("purchaseMode", "in_chat"),
                java.util.Map.entry("shopIntegration", "shopify"),
                java.util.Map.entry("productRange", "t1"),
                java.util.Map.entry("catalogUrl", "https://shop.example/catalog"),
                java.util.Map.entry("scrapeJobId", "aaaaaaaa-bbbb-4ccc-8ddd-eeeeeeeeeeee"),
                java.util.Map.entry("scrapeVerdict", "riuscito")));
        when(entitlements.catalogProbeSucceeded(eq("aaaaaaaa-bbbb-4ccc-8ddd-eeeeeeeeeeee"), any()))
                .thenReturn(true);
        service.registerCustomer(req);
        @SuppressWarnings("unchecked")
        ArgumentCaptor<java.util.Map<String, String>> profile = ArgumentCaptor.forClass(java.util.Map.class);
        verify(integrations).maybeFromSignup(any(), any(), eq("doc@example.com"), eq("Studio"),
                eq("ecommerce"), profile.capture());
        assertEquals("in_chat", profile.getValue().get("purchaseMode"));
        assertEquals("shopify", profile.getValue().get("shopIntegration"));
        assertEquals("riuscito", profile.getValue().get("scrapeVerdict"));
        ArgumentCaptor<Tenant> tenant = ArgumentCaptor.forClass(Tenant.class);
        verify(tenantRepository).save(tenant.capture());
        assertNotNull(tenant.getValue().getTrialStartedAt());
    }

    @Test
    void newReferralCodeSkipsExisting() {
        when(resellerRepository.existsByReferralCode(any())).thenReturn(true, true, false);
        String code = service.newReferralCode();
        assertTrue(code.startsWith("PARTNER"));
        assertEquals(13, code.length());
        verify(resellerRepository, times(3)).existsByReferralCode(any());
    }
}
