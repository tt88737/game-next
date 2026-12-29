package com.gamenext.system.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class OpsHelpArticleSaveReq {

    private Long id;

    @NotBlank(message = "文章分类不能为空")
    @Size(max = 20, message = "分类长度不能超过20")
    private String category;

    @NotBlank(message = "文章标题不能为空")
    @Size(max = 128, message = "标题长度不能超过128")
    private String title;

    @NotBlank(message = "文章内容不能为空")
    private String content;

    private Integer sortOrder;

    private Integer status;
}
