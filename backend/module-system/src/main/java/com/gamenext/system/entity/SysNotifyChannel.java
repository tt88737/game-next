package com.gamenext.system.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("sys_notify_channel")
public class SysNotifyChannel {

    @TableId(type = IdType.AUTO)
    private Long id;

    private String channelType;

    private String channelName;

    private String endpointConfig;

    private Integer status;

    private LocalDateTime updatedAt;
}
