package com.omero.auth.dto;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.ArrayList;
import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class PartnerApplicationRequest {
    @NotBlank
    @Size(max = 80)
    private String firstName;

    @NotBlank
    @Size(max = 80)
    private String lastName;

    @NotBlank
    @Email
    @Size(max = 254)
    private String email;

    @NotBlank
    @Size(min = 10, max = 128)
    private String password;

    @NotBlank
    private String confirmPassword;

    @NotBlank
    @Size(max = 40)
    private String phone;

    @NotBlank
    @Size(max = 200)
    private String legalName;

    @NotBlank
    @Pattern(regexp = "^[A-Za-z]{2}$")
    private String country;

    @NotBlank
    @Size(max = 20)
    private String vatNumber;

    @NotBlank
    @Size(max = 255)
    private String address;

    @Size(max = 200)
    private String activity;

    @NotBlank
    @Size(min = 50, max = 4000)
    private String intro;

    /** REFERRAL | RESELLER | BOTH — CHECK su resellers.interest (allineare SQL prima del flag API). */
    @NotBlank
    private String interest;

    /** Lingua del contratto (it, en, es, fr, nl, de). Il server la combina col paese (it vs fr-BE). */
    @NotBlank
    @Pattern(regexp = "^(it|en|es|fr|nl|de)$")
    private String contractLocale;

    @AssertTrue
    private boolean accountTerms;

    /** Accettati col contratto in area riservata; il form pubblico li invia a false. */
    private boolean ratesSummary;

    private boolean dpaAnnex3;

    private boolean marketing;
    private boolean profiling;

    @Builder.Default
    private List<PartnerConsentDto> consents = new ArrayList<>();

    @Size(max = 2048)
    private String turnstileToken;
}
