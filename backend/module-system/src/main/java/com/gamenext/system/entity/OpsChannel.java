package com.gamenext.system.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@TableName("ops_channel")
public class OpsChannel {

    @TableId(type = IdType.AUTO)
    private Long id;

    private String channelCode;

    private String channelName;

    private String domainUrl;

    private BigDecimal adCost;

    private Integer status;

    private LocalDateTime createdAt;

    private LocalDateTime updatedAt;
}
