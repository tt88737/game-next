package com.gamenext.game.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@TableName("game_provider")
public class GameProvider {

    public static final int STATUS_DISABLED = 0;
    public static final int STATUS_ENABLED = 1;
    public static final String WALLET_SEAMLESS = "SEAMLESS";
    public static final String WALLET_TRANSFER = "TRANSFER";

    @TableId(type = IdType.AUTO)
    private Long id;
    private String providerCode;
    private String providerName;
    private String apiGateway;
    private String merchantCode;
    private BigDecimal feeRate;
    private Integer sortOrder;
    private Integer status;
    private String remark;
    private String walletMode;
    private String appId;
    private String apiSecretEnc;
    private String callbackSecretEnc;
    private String ipWhitelist;
    private String currency;
    private String lang;
    private String extConfig;
    private LocalDateTime createTime;
    private LocalDateTime updateTime;
}
