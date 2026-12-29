package com.gamenext.member.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@TableName("risk_penalty_record")
public class RiskPenaltyRecord {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long userId;

    private String username;

    private String penaltyType;

    private BigDecimal amountDeducted;

    private String reason;

    private String operatorName;

    private LocalDateTime createdAt;
}
