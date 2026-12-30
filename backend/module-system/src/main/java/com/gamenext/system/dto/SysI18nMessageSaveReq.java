package com.gamenext.system.dto;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;

import java.util.Map;

@Data
public class SysI18nMessageSaveReq {

    private Long id;

    @NotBlank(message = "词条Key不能为空")
    private String msgKey;

    private String zhCn = "";

    private String enUs = "";

    private Map<String, String> translations;

    private String moduleName = "common";
}
