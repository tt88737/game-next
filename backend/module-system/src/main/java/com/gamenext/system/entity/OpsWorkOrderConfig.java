package com.gamenext.system.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("ops_work_order_config")
public class OpsWorkOrderConfig {

    @TableId(type = IdType.AUTO)
    private Long id;
    private String categoryCode;
    private String categoryName;
    private Integer slaMinutes;
    private String autoReply;
    private Integer sortOrder;
    private Integer status;
    private LocalDateTime createTime;
}
