package com.gamenext.member.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@TableName("member_rebate_record")
public class MemberRebateRecord {

    @TableId(type = IdType.AUTO)
    private Long id;
    private String orderNo;
    private Long beneficiaryId;
    private Long fromUserId;
    private Integer distance;
    private String gameKind;
    private BigDecimal betAmount;
    private BigDecimal rebateRate;
    private BigDecimal rebateAmount;
    private LocalDateTime createTime;
}
