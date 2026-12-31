package com.gamenext.system.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("member_legal_consent")
public class MemberLegalConsent {

    @TableId(type = IdType.AUTO)
    private Long id;
    private Long userId;
    private String docType;
    private String version;
    private String consentIp;
    private LocalDateTime createTime;
}
