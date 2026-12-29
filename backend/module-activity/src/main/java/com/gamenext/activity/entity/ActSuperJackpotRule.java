package com.gamenext.activity.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@TableName("act_super_jackpot_rule")
public class ActSuperJackpotRule {

    @TableId(type = IdType.AUTO)
    private Long id;
    private String ruleName;
    private String gameCode;
    private BigDecimal minBetAmount;
    private BigDecimal minMultiplier;
    private BigDecimal bonusAmount;
    private Integer sortOrder;
    private Integer status;
    private LocalDateTime createTime;
}
