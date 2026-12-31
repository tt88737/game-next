package com.gamenext.system.dto;

import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AgentMentorConfigDTO {

    private Boolean enabled;

    @Size(max = 64, message = "按钮文案不能超过 64 个字符")
    private String label;

    @Size(max = 512, message = "链接地址不能超过 512 个字符")
    private String url;
}
