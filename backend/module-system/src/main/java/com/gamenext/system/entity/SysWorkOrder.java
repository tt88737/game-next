package com.gamenext.system.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("sys_work_order")
public class SysWorkOrder {

    @TableId(type = IdType.AUTO)
    private Long id;
    private String orderNo;
    private Long userId;
    private String category;
    private String categoryCode;
    private String content;
    private String replyContent;
    private Integer status;
    private String replyBy;
    private LocalDateTime replyTime;
    private LocalDateTime slaDeadline;
    private LocalDateTime createTime;
}
