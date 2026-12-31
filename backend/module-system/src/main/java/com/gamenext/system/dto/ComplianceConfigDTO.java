package com.gamenext.system.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ComplianceConfigDTO {

    private Boolean adminRequire2faHighRisk;
    private Boolean requireAgeTerms;
    private Boolean enableCookieBanner;
    private Boolean enableResponsibleGaming;
    private Boolean requireKycForWithdraw;
}
