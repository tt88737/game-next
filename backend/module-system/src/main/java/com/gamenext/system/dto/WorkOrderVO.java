package com.gamenext.system.dto;

import lombok.Data;

import java.time.LocalDateTime;

@Data
public class WorkOrderVO {

    private Long id;
    private String orderNo;
    private Long userId;
    private String account;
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
