package com.gamenext.system.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("ops_feedback")
public class OpsFeedback {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long userId;

    private String username;

    private String title;

    private String content;

    private String replyContent;

    private String status;

    private LocalDateTime createdAt;

    private LocalDateTime repliedAt;
}
