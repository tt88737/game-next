package com.gamenext.system.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class LegalDocumentVO {

    private Long id;
    private String docType;
    private String locale;
    private String requestedLocale;
    private String version;
    private String title;
    private String contentMd;
    private Boolean requireReconsent;
    private Boolean published;
    private LocalDateTime updateTime;
}
