package com.gamenext.member.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@TableName("member_partner_tier")
public class MemberPartnerTier {

    @TableId(type = IdType.AUTO)
    private Long id;
    private String tierName;
    private Integer minActiveMembers;
    private BigDecimal minTeamBet;
    private BigDecimal bonusAmount;
    private Integer sortOrder;
    private Integer status;
    private LocalDateTime createTime;
}
