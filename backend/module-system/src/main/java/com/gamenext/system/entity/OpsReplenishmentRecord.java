package com.gamenext.system.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@TableName("ops_replenishment_record")
public class OpsReplenishmentRecord {

    public static final String STATUS_PENDING = "PENDING";
    public static final String STATUS_APPROVED = "APPROVED";
    public static final String STATUS_REJECTED = "REJECTED";

    @TableId(type = IdType.AUTO)
    private Long id;
    private String replenishNo;
    private String rechargeOrderNo;
    private Long userId;
    private String username;
    private String utrNo;
    private String channelCode;
    private BigDecimal amount;
    private String proofUrl;
    private String status;
    private String submitBy;
    private String auditBy;
    private String auditRemark;
    private LocalDateTime createTime;
    private LocalDateTime auditTime;
}
