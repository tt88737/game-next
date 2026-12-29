package com.gamenext.game.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Data
public class AdminCatalogSaveReq {

    @NotBlank(message = "游戏编码不能为空")
    private String gameCode;

    @NotBlank(message = "厂商编码不能为空")
    private String providerCode;

    @NotBlank(message = "大类编码不能为空")
    private String categoryCode;

    @NotBlank(message = "游戏名称不能为空")
    private String gameName;

    private String coverUrl;

    @NotNull(message = "状态不能为空")
    private Integer status;

    @NotNull(message = "排序不能为空")
    private Integer sortOrder;

    private String externalGameId;
    private Integer supportDemo;
    private String deviceType;
}
