package com.omero.auth.service;

import com.omero.auth.dto.RegisterRequest;
import com.omero.auth.dto.SocialUser;
import com.omero.auth.entity.Reseller;
import com.omero.auth.entity.Tenant;
import com.omero.auth.entity.User;
import com.omero.auth.repository.BusinessVerticalRepository;
import com.omero.auth.repository.ResellerRepository;
import com.omero.auth.repository.TenantRepository;
import com.omero.auth.repository.UserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.time.OffsetDateTime;
import java.util.Locale;
import java.util.Optional;
import java.util.regex.Pattern;

@Service
public class RegistrationService {

    private static final Logger log = LoggerFactory.getLogger(RegistrationService.class);
    private static final Pattern REFERRAL = Pattern.compile("^PARTNER[A-Z0-9]{4,6}$");
    private static final Pattern COUNTRY = Pattern.compile("^[A-Z]{2}$");
    private static final String ALPHANUM = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
    private static final SecureRandom RNG = new SecureRandom();

    private final UserRepository userRepository;
    private final TenantRepository tenantRepository;
    private final ResellerRepository resellerRepository;
    private final BusinessVerticalRepository verticalRepository;
    private final PasswordEncoder passwordEncoder;
    private final ChannelEntitlementClient entitlements;
    private final ContractAcceptanceService acceptance;
    private final IntegrationRequestService integrations;
    private final int demoDays;

    public RegistrationService(
            UserRepository userRepository,
            TenantRepository tenantRepository,
            ResellerRepository resellerRepository,
            BusinessVerticalRepository verticalRepository,
            PasswordEncoder passwordEncoder,
            ChannelEntitlementClient entitlements,
            ContractAcceptanceService acceptance) {
        this(userRepository, tenantRepository, resellerRepository, verticalRepository,
                passwordEncoder, entitlements, 7, acceptance, null);
    }

    @org.springframework.beans.factory.annotation.Autowired
    public RegistrationService(
            UserRepository userRepository,
            TenantRepository tenantRepository,
            ResellerRepository resellerRepository,
            BusinessVerticalRepository verticalRepository,
            PasswordEncoder passwordEncoder,
            ChannelEntitlementClient entitlements,
            @Value("${billing.demo-days:7}") int demoDays,
            ContractAcceptanceService acceptance,
            IntegrationRequestService integrations) {
        this.userRepository = userRepository;
        this.tenantRepository = tenantRepository;
        this.resellerRepository = resellerRepository;
        this.verticalRepository = verticalRepository;
        this.passwordEncoder = passwordEncoder;
        this.entitlements = entitlements;
        this.acceptance = acceptance;
        this.integrations = integrations;
        this.demoDays = Math.max(1, demoDays);
    }

    public record Result(User user, String referralCode) {}

    /**
     * Controlli su contratto e profilo che non richiedono l'OTP: chiamati da
     * {@code RegistrationOtpService.start} così il cliente scopre un contratto
     * mancante o non pubblicato prima dell'invio dell'email.
     */
    public void preflight(RegisterRequest request) {
        SignupDraft draft = contractAndProfile(request);
        boolean ok = catalogVerified(draft.vertical(), draft.profile());
        if (SectorOnboarding.catalogProbeRequired(draft.vertical(), draft.profile()) && !ok) {
            throw new IllegalArgumentException("Repeat catalog test");
        }
        stampCatalogVerdict(request, draft.vertical(), draft.profile(), ok);
    }

    @Transactional
    public Result registerCustomer(RegisterRequest request) {
        return registerCustomer(request, null);
    }

    @Transactional
    public Result registerCustomer(RegisterRequest request, ContractAcceptanceService.Evidence ev) {
        requirePlainPassword(request);
        return persistCustomer(request, ev, passwordEncoder.encode(request.getPassword()), null);
    }

    /** Solo da {@link RegistrationOtpService}: password e confirmPassword sono già BCrypt. */
    @Transactional
    public Result registerCustomerWithHash(RegisterRequest request, ContractAcceptanceService.Evidence ev) {
        return registerCustomerWithHash(request, ev, null);
    }

    @Transactional
    public Result registerCustomerWithHash(
            RegisterRequest request, ContractAcceptanceService.Evidence ev, Boolean catalogOk) {
        String hash = request.getPassword();
        if (hash == null || !hash.startsWith("$2") || hash.length() < 60
                || !hash.equals(request.getConfirmPassword())) {
            throw new IllegalArgumentException("Invalid request");
        }
        return persistCustomer(request, ev, hash, catalogOk);
    }

    private record SignupDraft(
            String email,
            String verticalRaw,
            String vertical,
            String country,
            java.util.Map<String, String> profile,
            boolean signed) {}

    private SignupDraft contractAndProfile(RegisterRequest request) {
        if (!request.isTermsAccepted()) {
            throw new IllegalArgumentException("Terms and conditions must be accepted");
        }
        if (!request.isDpaAccepted()) {
            throw new IllegalArgumentException("DPA must be accepted");
        }
        String verticalRaw = Optional.ofNullable(request.getVertical()).orElse("").trim();
        if (verticalRaw.isBlank()) {
            throw new IllegalArgumentException("Invalid vertical");
        }
        String vertical = TenantVerticals.normalizeVertical(verticalRaw);
        if (!verticalRepository.existsByCodeAndActiveTrue(vertical)) {
            throw new IllegalArgumentException("Invalid vertical");
        }
        String country = Optional.ofNullable(request.getCountry()).orElse("").trim().toUpperCase(Locale.ROOT);
        if (!country.isBlank() && !COUNTRY.matcher(country).matches()) {
            throw new IllegalArgumentException("Invalid country");
        }
        java.util.Map<String, String> profile = SectorOnboarding.sanitize(vertical, request.getOnboardingProfile());
        SectorOnboarding.requireAcceptedContract(profile);
        acceptance.requirePublished(profile.get("contractLanguage"), profile.get("contractCountry"));
        boolean signed = true;
        if (country.isBlank()) {
            country = profile.getOrDefault("contractCountry", "");
        }
        if (!country.equals(profile.get("contractCountry"))) {
            throw new IllegalArgumentException("Invalid country");
        }
        return new SignupDraft(
                normalizeEmail(request.getEmail()), verticalRaw, vertical, country, profile, signed);
    }

    private static void requirePlainPassword(RegisterRequest request) {
        if (request.getPassword() == null || request.getPassword().length() < 6) {
            throw new IllegalArgumentException("Password too short");
        }
        if (!request.getPassword().equals(request.getConfirmPassword())) {
            throw new IllegalArgumentException("Passwords do not match");
        }
    }

    private Result persistCustomer(
            RegisterRequest request,
            ContractAcceptanceService.Evidence ev,
            String passwordHash,
            Boolean catalogOkOverride) {
        SignupDraft draft = contractAndProfile(request);
        if (userRepository.existsByEmailIgnoreCase(draft.email())) {
            throw new IllegalArgumentException("Email already registered");
        }
        String email = draft.email();
        String verticalRaw = draft.verticalRaw();
        String vertical = draft.vertical();
        String country = draft.country();
        java.util.Map<String, String> profile = draft.profile();

        Tenant tenant = newDemoTenant(
                email,
                request.getCompanyName(),
                vertical,
                TenantVerticals.normalizeBusinessType(verticalRaw),
                country);
        tenant.setCompanyName(request.getCompanyName());
        tenant.setVatNumber(request.getVatNumber());
        tenant.setBookingNotificationEmail(
                resolveBookingNotificationEmail(email, request.getBookingNotificationEmail()));
        tenant.setContractLanguage(profile.get("contractLanguage"));
        boolean catalogOk = catalogOkOverride != null
                ? catalogOkOverride
                : catalogVerified(vertical, profile);
        if (SectorOnboarding.catalogProbeRequired(vertical, profile) && !catalogOk) {
            throw new IllegalArgumentException("Repeat catalog test");
        }
        stampProfileVerdict(profile, vertical, catalogOk);
        tenant.setOnboardingProfile(SectorOnboarding.withPlanIntent(
                SectorOnboarding.toJson(vertical, profile),
                request.getPlanIntent()));
        boolean openTrial = SectorOnboarding.shouldOpenTrial(vertical, profile, catalogOk);
        if (openTrial) {
            startDemoClock(tenant);
        }
        attributeReseller(tenant, request.getReferralCode());
        User user;
        try {
            tenant = tenantRepository.save(tenant);
            tenantRepository.flush();
            user = new User();
            user.setEmail(email);
            user.setPasswordHash(passwordHash);
            user.setFirstName(request.getFirstName());
            user.setLastName(request.getLastName());
            user.setPlanId("demo");
            user.setTenantId(tenant.getId());
            user.setBusinessName(request.getCompanyName());
            user.setActive(true);
            user.setReseller(false);
            user.setTenantAdmin(true);
            user = userRepository.save(user);
            userRepository.flush();
        } catch (DataIntegrityViolationException e) {
            throw new IllegalArgumentException("Email already registered");
        }
        if (draft.signed()) {
            acceptance.record(
                    tenant.getId(),
                    user.getId(),
                    profile.get("contractLanguage"),
                    profile.get("contractCountry"),
                    "registration",
                    ev);
        }
        if (openTrial) {
            scheduleTrialConfig(tenant.getId(), tenant.getBusinessType());
        }
        enqueueShopIntegration(tenant, user, vertical, profile);
        return new Result(user, null);
    }

    /**
     * Social signup: tenant.vertical stays null until {@link #completeProfile}.
     * Auth returns {@code profileIncomplete}; the SPA must send the user to
     * /customer-registration. Login and GET /plan repeat the same flag so a
     * tenant cannot sit on the dashboard without a sector.
     */
    @Transactional
    public User createFromSocial(String provider, SocialUser socialUser) {
        if (socialUser == null || !socialUser.isEmailVerified()) {
            throw new SecurityException("Invalid credentials");
        }
        String email = normalizeEmail(socialUser.getEmail());
        Tenant tenant = newDemoTenant(email, email, null, null, null);
        tenant = tenantRepository.save(tenant);

        User user = new User();
        user.setEmail(email);
        user.setFirstName(socialUser.getGivenName());
        user.setLastName(socialUser.getFamilyName());
        user.setPlanId("demo");
        user.setTenantId(tenant.getId());
        user.setActive(true);
        user.setReseller(false);
        user.setTenantAdmin(true);
        if ("google".equalsIgnoreCase(provider)) {
            user.setGoogleId(socialUser.getSub());
        } else {
            user.setFacebookId(socialUser.getSub());
        }
        return userRepository.save(user);
    }

    @Transactional
    public void completeProfile(
            java.util.UUID userId,
            String verticalRaw,
            String companyName,
            String bookingNotificationEmail) {
        completeProfile(userId, verticalRaw, companyName, bookingNotificationEmail, null, null);
    }

    @Transactional
    public void completeProfile(
            java.util.UUID userId,
            String verticalRaw,
            String companyName,
            String bookingNotificationEmail,
            java.util.Map<String, String> onboardingProfile) {
        completeProfile(userId, verticalRaw, companyName, bookingNotificationEmail, onboardingProfile, null);
    }

    @Transactional
    public void completeProfile(
            java.util.UUID userId,
            String verticalRaw,
            String companyName,
            String bookingNotificationEmail,
            java.util.Map<String, String> onboardingProfile,
            ContractAcceptanceService.Evidence ev) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new SecurityException("Invalid credentials"));
        if (user.getTenantId() == null) {
            throw new IllegalArgumentException("Invalid request");
        }
        String raw = Optional.ofNullable(verticalRaw).orElse("").trim();
        if (raw.isBlank()) {
            throw new IllegalArgumentException("Invalid vertical");
        }
        String vertical = TenantVerticals.normalizeVertical(raw);
        if (!verticalRepository.existsByCodeAndActiveTrue(vertical)) {
            throw new IllegalArgumentException("Invalid vertical");
        }
        Tenant tenant = tenantRepository.findById(user.getTenantId())
                .orElseThrow(() -> new IllegalArgumentException("Invalid request"));
        if (tenant.getVertical() != null && !tenant.getVertical().isBlank()) {
            throw new IllegalArgumentException("Invalid request");
        }
        java.util.Map<String, String> profile = SectorOnboarding.sanitize(vertical, onboardingProfile);
        SectorOnboarding.requireAcceptedContract(profile);
        acceptance.requirePublished(profile.get("contractLanguage"), profile.get("contractCountry"));
        boolean catalogOk = catalogVerified(vertical, profile);
        if (SectorOnboarding.catalogProbeRequired(vertical, profile) && !catalogOk) {
            throw new IllegalArgumentException("Repeat catalog test");
        }
        stampProfileVerdict(profile, vertical, catalogOk);
        tenant.setVertical(vertical);
        tenant.setBusinessType(TenantVerticals.normalizeBusinessType(raw));
        if (companyName != null && !companyName.isBlank()) {
            String name = companyName.trim();
            tenant.setCompanyName(name);
            tenant.setName(name);
            user.setBusinessName(name);
            userRepository.save(user);
        }
        String loginEmail = normalizeEmail(user.getEmail());
        tenant.setBookingNotificationEmail(
                resolveBookingNotificationEmail(loginEmail, bookingNotificationEmail));
        tenant.setOnboardingProfile(SectorOnboarding.toJson(vertical, profile));
        tenant.setCountry(profile.get("contractCountry"));
        tenant.setContractLanguage(profile.get("contractLanguage"));
        boolean openTrial = SectorOnboarding.shouldOpenTrial(vertical, profile, catalogOk);
        if (openTrial) {
            startDemoClock(tenant);
        }
        tenantRepository.save(tenant);
        acceptance.record(
                tenant.getId(),
                user.getId(),
                profile.get("contractLanguage"),
                profile.get("contractCountry"),
                "social_signup",
                ev);
        if (openTrial) {
            scheduleTrialConfig(tenant.getId(), tenant.getBusinessType());
        }
        enqueueShopIntegration(tenant, user, vertical, profile);
    }

    boolean catalogVerified(String vertical, java.util.Map<String, String> profile) {
        if (!SectorOnboarding.catalogProbeRequired(vertical, profile)) {
            return true;
        }
        return entitlements.catalogProbeSucceeded(
                profile.get("scrapeJobId"), profile.get("catalogUrl"));
    }

    private static void stampCatalogVerdict(
            RegisterRequest request, String vertical, java.util.Map<String, String> profile, boolean ok) {
        if (request.getOnboardingProfile() == null) {
            return;
        }
        if (SectorOnboarding.catalogProbeRequired(vertical, profile)) {
            request.getOnboardingProfile().put("scrapeVerdict", ok ? "riuscito" : "fallito");
        }
    }

    private static void stampProfileVerdict(
            java.util.Map<String, String> profile, String vertical, boolean ok) {
        if (SectorOnboarding.catalogProbeRequired(vertical, profile)) {
            profile.put("scrapeVerdict", ok ? "riuscito" : "fallito");
        }
    }

    /** LLM HTTP after DB commit so a remote error does not roll back the tenant. */
    private void scheduleTrialConfig(java.util.UUID tenantId, String businessType) {
        entitlements.startTrialConfig(tenantId, businessType);
    }

    private void enqueueShopIntegration(Tenant tenant, User user, String vertical, java.util.Map<String, String> profile) {
        if (integrations == null) {
            return;
        }
        integrations.maybeFromSignup(
                tenant.getId(),
                user.getId(),
                user.getEmail(),
                tenant.getCompanyName(),
                vertical,
                profile);
    }

    @Transactional
    public void updateBookingNotificationEmail(java.util.UUID userId, String bookingNotificationEmail) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new SecurityException("Invalid credentials"));
        if (user.getTenantId() == null) {
            throw new IllegalArgumentException("Invalid request");
        }
        Tenant tenant = tenantRepository.findById(user.getTenantId())
                .orElseThrow(() -> new IllegalArgumentException("Invalid request"));
        String loginEmail = normalizeEmail(user.getEmail());
        tenant.setBookingNotificationEmail(
                resolveBookingNotificationEmail(loginEmail, bookingNotificationEmail));
        tenantRepository.save(tenant);
    }

    /**
     * Same as login email → store null (fallback to tenants.email / users.email).
     * Different address → store normalized override.
     */
    static String resolveBookingNotificationEmail(String registrationEmail, String raw) {
        String login = normalizeEmail(registrationEmail);
        String alt = raw == null ? "" : raw.trim().toLowerCase(Locale.ROOT);
        if (alt.isBlank() || alt.equals(login)) {
            return null;
        }
        if (!alt.contains("@") || alt.length() > 254) {
            throw new IllegalArgumentException("Invalid booking notification email");
        }
        return alt;
    }

    private Tenant newDemoTenant(String email, String name, String vertical, String businessType, String country) {
        Tenant tenant = new Tenant();
        tenant.setName(Optional.ofNullable(name).filter(s -> !s.isBlank()).orElse(email));
        tenant.setEmail(email);
        tenant.setStatus("demo");
        tenant.setVertical(vertical);
        tenant.setBusinessType(businessType);
        tenant.setCountry(country);
        tenant.setDataRegion("eu");
        tenant.setLastSeenAt(OffsetDateTime.now());
        return tenant;
    }

    /** 7-day demo: 3d-left at start+4d, 1d-left at start+(n-1), last day at start+n. */
    void startDemoClock(Tenant tenant) {
        OffsetDateTime start = OffsetDateTime.now();
        tenant.setTrialStartedAt(start);
        tenant.setTrialDays(demoDays);
        tenant.setTrialConfigPending(true);
        tenant.setTrialConfigAttempts(0);
        tenant.setTrialReminder3dAt(start.plusDays(Math.max(1, demoDays - 3)));
        tenant.setTrialReminder1dAt(start.plusDays(Math.max(1, demoDays - 1)));
        tenant.setTrialReminder0dAt(start.plusDays(demoDays));
    }

    private void attributeReseller(Tenant tenant, String rawCode) {
        if (rawCode == null || rawCode.isBlank()) {
            return;
        }
        String code = rawCode.trim().toUpperCase(Locale.ROOT);
        if (!REFERRAL.matcher(code).matches()) {
            log.info("Ignoring invalid referral format during registration");
            return;
        }
        resellerRepository.findByReferralCodeAndStatus(code, "active").ifPresentOrElse(reseller -> {
            if (tenant.getResellerId() == null) {
                tenant.setResellerId(reseller.getId());
                tenant.setResellerAttributedAt(OffsetDateTime.now());
            }
        }, () -> log.info("Referral code not active, continuing without reseller: {}", code));
    }

    String newReferralCode() {
        for (int i = 0; i < 20; i++) {
            String code = "PARTNER" + randomCode(6);
            if (!resellerRepository.existsByReferralCode(code)) {
                return code;
            }
        }
        throw new IllegalStateException("Could not allocate referral code");
    }

    public static String normalizeEmail(String email) {
        if (email == null) {
            throw new IllegalArgumentException("Invalid request");
        }
        return email.trim().toLowerCase(Locale.ROOT);
    }

    private static String randomCode(int len) {
        StringBuilder sb = new StringBuilder(len);
        for (int i = 0; i < len; i++) {
            sb.append(ALPHANUM.charAt(RNG.nextInt(ALPHANUM.length())));
        }
        return sb.toString();
    }
}
