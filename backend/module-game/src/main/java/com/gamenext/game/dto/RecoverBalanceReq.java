package com.gamenext.game.dto;

import lombok.Data;

import java.util.List;

@Data
public class RecoverBalanceReq {

    private List<Long> ids;
    private Long userId;
    private String providerCode;
    private String remark;
}
