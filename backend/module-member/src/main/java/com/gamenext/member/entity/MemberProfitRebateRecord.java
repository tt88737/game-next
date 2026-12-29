package com.gamenext.member.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@TableName("member_profit_rebate_record")
public class MemberProfitRebateRecord {

    @TableId(type = IdType.AUTO)
    private Long id;
    private String periodKey;
    private Long agentUserId;
    private BigDecimal teamBet;
    private BigDecimal teamWin;
    private BigDecimal netProfitLoss;
    private BigDecimal carryOverPrev;
    private BigDecimal rebateRate;
    private BigDecimal rebateAmount;
    private String status;
    private LocalDateTime createTime;
}
