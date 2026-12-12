package com.omero.auth.controller;

import com.omero.auth.dto.AuthResponse;
import com.omero.auth.dto.CompleteProfileRequest;
import com.omero.auth.dto.EmailLookupRequest;
import com.omero.auth.dto.LoginRequest;
import com.omero.auth.dto.RegisterRequest;
import com.omero.auth.dto.RegisterVerifyRequest;
import com.omero.auth.dto.ResetPasswordRequest;
import com.omero.auth.dto.SocialLoginResponse;
import com.omero.auth.dto.SocialUser;
import com.omero.auth.dto.TenantSettingsRequest;
import com.omero.auth.entity.Tenant;
import com.omero.auth.entity.User;
import com.omero.auth.repository.TenantRepository;
import com.omero.auth.repository.UserRepository;
import com.omero.auth.security.JwtTokenProvider;
import com.omero.auth.service.PasswordResetService;
import com.omero.auth.service.PlanAccessService;
import com.omero.auth.service.ContractAcceptanceService;
import com.omero.auth.service.PartnerProgramService;
import com.omero.auth.service.RegistrationOtpService;
import com.omero.auth.service.RegistrationService;
import com.omero.auth.service.SocialTokenValidator;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.bind.annotation.*;

import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/auth")
@RequiredArgsConstructor
public class AuthController {

    private final RegistrationService registrationService;
    private final UserRepository userRepository;
    private final TenantRepository tenantRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtTokenProvider jwtTokenProvider;
    private final PlanAccessService planAccessService;
    private final SocialTokenValidator socialTokenValidator;
    private final PasswordResetService passwordResetService;
    private final RegistrationOtpService registrationOtpService;

    @PostMapping("/register/lookup")
    public ResponseEntity<Map<String, Object>> lookupEmail(@RequestBody @Valid EmailLookupRequest request) {
        boolean exists = registrationOtpService.emailRegistered(request.getEmail());
        return ResponseEntity.ok(Map.of("success", true, "exists", exists));
    }

    @PostMapping("/register/start")
    public ResponseEntity<Map<String, Object>> startRegister(
            @RequestBody @Valid RegisterRequest request, HttpServletRequest http) {
        registrationOtpService.start(request, evidence(http));
        return ResponseEntity.ok(Map.of("success", true, "pending", true));
    }

    @PostMapping("/register")
    public ResponseEntity<Map<String, Object>> register(
            @RequestBody @Valid RegisterRequest request, HttpServletRequest http) {
        return startRegister(request, http);
    }

    @PostMapping("/register/verify")
    public ResponseEntity<AuthResponse> verifyRegister(
            @RequestBody @Valid RegisterVerifyRequest request,
            HttpServletRequest http) {
        RegistrationService.Result result = registrationOtpService.verify(
                request.getEmail(), request.getCode(), evidence(http));
        String token = jwtTokenProvider.generateToken(result.user());
        return ResponseEntity.ok(AuthResponse.builder()
                .success(true)
                .message("Registration successful")
                .token(token)
                .build());
    }

    @PostMapping("/register/resend")
    public ResponseEntity<Map<String, Object>> resendRegister(@RequestBody @Valid EmailLookupRequest request) {
        registrationOtpService.resend(request.getEmail());
        return ResponseEntity.ok(Map.of("success", true, "pending", true));
    }

    @PostMapping("/reseller/register")
    public ResponseEntity<Void> registerReseller() {
        return ResponseEntity.status(410).build();
    }

    @PostMapping("/forgot-password")
    public ResponseEntity<Map<String, Object>> forgotPassword(@RequestBody Map<String, String> body) {
        passwordResetService.forgot(body == null ? null : body.get("email"));
        return ResponseEntity.ok(Map.of("success", true));
    }

    @PostMapping("/reset-password")
    public ResponseEntity<Map<String, Object>> resetPassword(@RequestBody @Valid ResetPasswordRequest request) {
        passwordResetService.reset(request.getToken(), request.getPassword());
        return ResponseEntity.ok(Map.of("success", true));
    }

    @PostMapping("/login")
    public ResponseEntity<AuthResponse> login(@RequestBody @Valid LoginRequest request) {
        User user = userRepository.findByEmailIgnoreCase(RegistrationService.normalizeEmail(request.getEmail()))
                .orElseThrow(() -> new SecurityException("Invalid credentials"));
        if (user.getPasswordHash() == null || !passwordEncoder.matches(request.getPassword(), user.getPasswordHash())) {
            throw new SecurityException("Invalid credentials");
        }
        if (!user.isActive()) {
            throw new SecurityException("Invalid credentials");
        }
        String token = jwtTokenProvider.generateToken(user);
        return ResponseEntity.ok(AuthResponse.builder()
                .success(true)
                .message("Login successful")
                .token(token)
                .profileIncomplete(tenantVerticalMissing(user))
                .build());
    }

    @GetMapping("/social/config")
    public Map<String, Object> socialConfig() {
        return Map.of(
                "googleEnabled", socialTokenValidator.isGoogleEnabled(),
                "googleClientId", socialTokenValidator.getGoogleClientId() == null
                        ? "" : socialTokenValidator.getGoogleClientId(),
                "facebookEnabled", socialTokenValidator.isFacebookEnabled(),
                "facebookAppId", socialTokenValidator.getFacebookAppId() == null
                        ? "" : socialTokenValidator.getFacebookAppId()
        );
    }

    @PostMapping("/social/{provider}")
    public ResponseEntity<SocialLoginResponse> socialLogin(
            @PathVariable String provider,
            @RequestBody Map<String, String> body) {
        if (!"google".equalsIgnoreCase(provider) && !"facebook".equalsIgnoreCase(provider)) {
            throw new IllegalArgumentException("Invalid request");
        }
        // Campo unico "id_token": per google è il JWT di Google Identity Services;
        // per facebook è l'access token opaco di FB.login (authResponse.accessToken).
        // Il path /social/{provider} decide il validatore, non il nome del campo.
        String idToken = body == null ? null : body.get("id_token");
        SocialUser socialUser = socialTokenValidator.validate(provider, idToken);
        if (!socialUser.isEmailVerified()) {
            throw new SecurityException("Invalid credentials");
        }
        User user = userRepository.findByEmailIgnoreCase(RegistrationService.normalizeEmail(socialUser.getEmail()))
                .map(existing -> linkExisting(provider, existing, socialUser))
                .orElseGet(() -> registrationService.createFromSocial(provider, socialUser));
        if (!user.isActive()) {
            throw new SecurityException("Invalid credentials");
        }
        String jwt = jwtTokenProvider.generateToken(user);
        boolean incomplete = tenantVerticalMissing(user);
        return ResponseEntity.ok(SocialLoginResponse.builder()
                .success(true)
                .message("Login successful")
                .token(jwt)
                .profileIncomplete(incomplete)
                .build());
    }

    @PostMapping("/complete-profile")
    public ResponseEntity<Map<String, Object>> completeProfile(
            @RequestBody @Valid CompleteProfileRequest request,
            HttpServletRequest http) {
        registrationService.completeProfile(
                currentUserId(),
                request.getVertical(),
                request.getCompanyName(),
                request.getBookingNotificationEmail(),
                request.getOnboardingProfile(),
                evidence(http));
        return ResponseEntity.ok(Map.of("success", true));
    }

    @PatchMapping("/tenant-settings")
    public ResponseEntity<Map<String, Object>> updateTenantSettings(
            @RequestBody @Valid TenantSettingsRequest request) {
        registrationService.updateBookingNotificationEmail(
                currentUserId(), request.getBookingNotificationEmail());
        return ResponseEntity.ok(Map.of("success", true));
    }

    @GetMapping("/plan")
    public ResponseEntity<Map<String, Object>> currentPlan() {
        UUID uid = currentUserId();
        PlanAccessService.Entitlement e = planAccessService.resolveByUserId(uid);
        Map<String, Object> body = new java.util.LinkedHashMap<>();
        body.put("planId", e.planId() == null ? "" : e.planId());
        body.put("tenantStatus", e.tenantStatus() == null ? "" : e.tenantStatus());
        String businessType = "";
        String registrationEmail = "";
        String bookingNotificationEmail = "";
        User user = userRepository.findById(uid).orElse(null);
        if (user != null) {
            registrationEmail = user.getEmail() == null ? "" : user.getEmail();
            if (user.getTenantId() != null) {
                Tenant tenant = tenantRepository.findById(user.getTenantId()).orElse(null);
                if (tenant != null) {
                    if (tenant.getBusinessType() != null && !tenant.getBusinessType().isBlank()) {
                        businessType = tenant.getBusinessType();
                    } else if (tenant.getVertical() != null) {
                        businessType = tenant.getVertical();
                    }
                    if (tenant.getEmail() != null && !tenant.getEmail().isBlank()) {
                        registrationEmail = tenant.getEmail();
                    }
                    if (tenant.getBookingNotificationEmail() != null
                            && !tenant.getBookingNotificationEmail().isBlank()) {
                        bookingNotificationEmail = tenant.getBookingNotificationEmail();
                    } else {
                        bookingNotificationEmail = registrationEmail;
                    }
                }
            }
        }
        body.put("businessType", businessType);
        body.put("registrationEmail", registrationEmail);
        body.put("bookingNotificationEmail", bookingNotificationEmail);
        body.put("profileIncomplete", user != null && tenantVerticalMissing(user));
        return ResponseEntity.ok(body);
    }

    private static ContractAcceptanceService.Evidence evidence(HttpServletRequest http) {
        return new ContractAcceptanceService.Evidence(
                PartnerProgramService.clientIp(http),
                PartnerProgramService.userAgent(http));
    }

    private UUID currentUserId() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !(auth.getPrincipal() instanceof UUID uid)) {
            throw new SecurityException("Invalid credentials");
        }
        return uid;
    }

    /**
     * Asimmetria intenzionale, non un bug. Facebook non ha un flag email_verified affidabile
     * (SocialTokenValidator): un account email/password esistente non si collega al primo login Facebook.
     * Google: se googleId è null lo imposta (l'email è verificata da Google).
     * Facebook: se facebookId è null, o è un altro sub, SecurityException. Si rientra solo se
     * facebookId è già quello; un account nuovo nasce in createFromSocial, che setta facebookId alla creazione.
     */
    private User linkExisting(String provider, User existing, SocialUser socialUser) {
        String sub = socialUser.getSub();
        if ("google".equalsIgnoreCase(provider)) {
            if (existing.getGoogleId() != null && !existing.getGoogleId().equals(sub)) {
                throw new SecurityException("Invalid credentials");
            }
            if (existing.getGoogleId() == null) {
                existing.setGoogleId(sub);
            }
        } else if ("facebook".equalsIgnoreCase(provider)) {
            if (existing.getFacebookId() == null || !existing.getFacebookId().equals(sub)) {
                throw new IllegalArgumentException("Use password or Google to link this account");
            }
        }
        return userRepository.save(existing);
    }

    private boolean tenantVerticalMissing(User user) {
        if (user.getTenantId() == null) {
            return true;
        }
        return tenantRepository.findById(user.getTenantId())
                .map(Tenant::getVertical)
                .map(v -> v == null || v.isBlank())
                .orElse(true);
    }
}
