package com.gamenext.member.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class KycSubmissionVO {

    private Long id;
    private Long userId;
    private String account;
    private String realName;
    private String idType;
    private String idNumberMasked;
    private String frontImageUrl;
    private String backImageUrl;
    private String selfieUrl;
    private String status;
    private String rejectReason;
    private Long reviewerId;
    private LocalDateTime reviewTime;
    private LocalDateTime createTime;
}
