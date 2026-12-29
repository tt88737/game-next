package com.gamenext.system.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("ops_app_download")
public class OpsAppDownload {

    @TableId(type = IdType.AUTO)
    private Long id;

    private String channelCode;

    private String platform;

    private String versionName;

    private String downloadUrl;

    private Integer forceUpdate;

    private String releaseNotes;

    private Long downloadCount;

    private Integer status;

    private LocalDateTime updateTime;
}
