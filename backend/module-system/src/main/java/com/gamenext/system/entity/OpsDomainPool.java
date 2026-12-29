package com.gamenext.system.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("ops_domain_pool")
public class OpsDomainPool {

    @TableId(type = IdType.AUTO)
    private Long id;

    private String domainUrl;

    private String domainType;

    private String channelCode;

    private String status;

    private Integer isPrimary;

    private LocalDateTime lastCheckTime;

    private Integer lastCheckOk;

    private String remark;

    private LocalDateTime createTime;
}
