package com.gamenext.system.dto;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;

@Data
public class MessageSendReq {

    /**
     * 指定会员账号（非空时优先按账号定位会员，否则使用 userId，0 表示全员群发）
     */
    private String account;

    private Long userId = 0L;

    @NotBlank(message = "消息标题不能为空")
    private String title;

    @NotBlank(message = "消息内容不能为空")
    private String content;
}
