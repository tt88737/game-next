package com.gamenext.system.dto;

import lombok.Data;

import java.time.LocalDateTime;

@Data
public class OpsFeedbackVO {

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
