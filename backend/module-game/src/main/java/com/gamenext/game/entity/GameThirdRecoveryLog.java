package com.gamenext.game.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@TableName("game_third_recovery_log")
public class GameThirdRecoveryLog {

    @TableId(type = IdType.AUTO)
    private Long id;
    private String recoveryNo;
    private Long userId;
    private String providerCode;
    private BigDecimal amount;
    private String status;
    private String operatorName;
    private String remark;
    private LocalDateTime createTime;
}
