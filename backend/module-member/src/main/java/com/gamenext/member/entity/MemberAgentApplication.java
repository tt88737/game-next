package com.gamenext.member.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("member_agent_application")
public class MemberAgentApplication {

    @TableId(type = IdType.AUTO)
    private Long id;
    private Long userId;
    private String account;
    private String contactInfo;
    private String promoPlan;
    private String status;
    private String auditBy;
    private String auditRemark;
    private LocalDateTime createTime;
    private LocalDateTime auditTime;
}
