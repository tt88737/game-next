package com.gamenext.activity.dto;

import lombok.Data;

import java.time.LocalDateTime;

@Data
public class MemberAddressVO {

    private Long id;
    private String receiverName;
    private String receiverPhone;
    private String detailAddress;
    private Integer isDefault;
    private LocalDateTime createdAt;
}
