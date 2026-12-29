package com.gamenext.system.dto;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;

@Data
public class NoticeCreateReq {

    @NotBlank(message = "公告标题不能为空")
    private String title;

    @NotBlank(message = "公告内容不能为空")
    private String content;

    private Integer status = 1;

    private Integer sortOrder = 0;

    private String noticeType = "NORMAL";

    private String imageUrl;
}
