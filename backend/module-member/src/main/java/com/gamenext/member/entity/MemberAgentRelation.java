package com.gamenext.member.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("member_agent_relation")
public class MemberAgentRelation {

    private Long userId;
    private Long ancestorId;
    private Integer distance;
    private LocalDateTime createTime;
}
