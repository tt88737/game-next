package com.gamenext.member.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("member_event_consume_log")
public class MemberEventConsumeLog {

    @TableId(type = IdType.AUTO)
    private Long id;
    private String consumer;
    private String eventKey;
    private LocalDateTime createTime;
}
