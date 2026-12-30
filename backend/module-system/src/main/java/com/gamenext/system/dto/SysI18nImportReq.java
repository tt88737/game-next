package com.gamenext.system.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import lombok.Data;

import java.util.Map;

@Data
public class SysI18nImportReq {

    @NotBlank(message = "目标语种不能为空")
    private String locale;

    private String moduleName = "common";

    @NotEmpty(message = "导入词条不能为空")
    private Map<String, String> entries;
}
