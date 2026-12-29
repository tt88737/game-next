package com.gamenext.member.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@TableName("member_rebate_config")
public class MemberRebateConfig {

    @TableId(type = IdType.AUTO)
    private Long id;
    private Integer levelNo;
    private String levelName;
    private BigDecimal rebateRate;
    private Integer status;
    private LocalDateTime updateTime;
}
