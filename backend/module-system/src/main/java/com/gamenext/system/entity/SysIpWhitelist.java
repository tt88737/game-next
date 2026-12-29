package com.gamenext.system.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("sys_ip_whitelist")
public class SysIpWhitelist {

    @TableId(type = IdType.AUTO)
    private Long id;

    private String ipAddress;

    private String remark;

    private Integer status;

    private LocalDateTime createdAt;
}
