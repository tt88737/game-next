package com.gamenext.system.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("sys_notify_log")
public class SysNotifyLog {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long channelId;

    private String channelType;

    private String bizType;

    private String target;

    private String content;

    private String sendStatus;

    private String providerMsgId;

    private String errorMsg;

    private LocalDateTime createdAt;
}
