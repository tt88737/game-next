package com.gamenext.member.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@TableName("member_vip_reward_record")
public class MemberVipRewardRecord {

    @TableId(type = IdType.AUTO)
    private Long id;
    private String orderNo;
    private Long userId;
    private String rewardType;
    private Integer levelId;
    private String periodKey;
    private BigDecimal amount;
    private LocalDateTime createTime;
}
