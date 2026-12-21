package com.omero.auth.dto;

import jakarta.validation.constraints.NotBlank;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class PartnerContractCreateRequest {
    /** REFERRAL | RESELLER | SALES (legacy CUSTOM | ZONE | CODE | DPA ancora accettati). */
    @NotBlank
    private String type;
}
