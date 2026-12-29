package com.gamenext.member.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("member_vip_log")
public class MemberVipLog {

    @TableId(type = IdType.AUTO)
    private Long id;
    private Long userId;
    private String sourceType;
    private String sourceOrderNo;
    private Long expDelta;
    private Long expAfter;
    private Integer levelBefore;
    private Integer levelAfter;
    private LocalDateTime createTime;
}
