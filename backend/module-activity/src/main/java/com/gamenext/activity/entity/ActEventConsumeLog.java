package com.gamenext.activity.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("act_event_consume_log")
public class ActEventConsumeLog {

    @TableId(type = IdType.AUTO)
    private Long id;

    private String consumer;

    private String eventKey;

    private LocalDateTime createTime;
}
