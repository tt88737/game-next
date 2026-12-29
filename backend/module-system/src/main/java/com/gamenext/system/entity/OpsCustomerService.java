package com.gamenext.system.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("ops_customer_service")
public class OpsCustomerService {

    @TableId(type = IdType.AUTO)
    private Long id;
    private String groupName;
    private String serviceName;
    private String channelType;
    private String contactUrl;
    private Integer sortOrder;
    private Integer status;
    private LocalDateTime createdAt;
}
