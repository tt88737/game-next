package com.gamenext.member.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class MemberBlacklistCreateReq {

    private Long userId;

    private String username;

    @NotBlank(message = "限制类型不能为空")
    private String blockType;

    @Size(max = 255, message = "原因长度不能超过255")
    private String reason;
}
