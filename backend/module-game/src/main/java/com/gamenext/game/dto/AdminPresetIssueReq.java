package com.gamenext.game.dto;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;

@Data
public class AdminPresetIssueReq {

    @NotBlank(message = "预设开奖结果不能为空")
    private String presetResult;
}
