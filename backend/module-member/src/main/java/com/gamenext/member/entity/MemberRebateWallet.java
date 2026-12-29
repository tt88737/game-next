package com.gamenext.member.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@TableName("member_rebate_wallet")
public class MemberRebateWallet {

    @TableId(type = IdType.INPUT)
    private Long userId;
    private BigDecimal pendingAmount;
    private BigDecimal totalClaimedAmount;
    private LocalDateTime updateTime;
}
