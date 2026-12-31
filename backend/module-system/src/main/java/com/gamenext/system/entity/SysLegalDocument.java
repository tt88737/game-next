package com.gamenext.system.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("sys_legal_document")
public class SysLegalDocument {

    @TableId(type = IdType.AUTO)
    private Long id;
    private String docType;
    private String locale;
    private String version;
    private String title;
    private String contentMd;
    private String contentHtml;
    private Integer requireReconsent;
    private Integer published;
    private LocalDateTime updateTime;
}
