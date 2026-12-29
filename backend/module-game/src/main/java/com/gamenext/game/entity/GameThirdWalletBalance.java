package com.gamenext.game.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@TableName("game_third_wallet_balance")
public class GameThirdWalletBalance {

    @TableId(type = IdType.AUTO)
    private Long id;
    private Long userId;
    private String providerCode;
    private BigDecimal balance;
    private LocalDateTime updateTime;
}
