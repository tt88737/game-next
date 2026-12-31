package com.gamenext.member.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("member_user")
public class MemberUser {

    @TableId(type = IdType.AUTO)
    private Long id;
    private String account;
    private String passwordHash;
    private String nickname;
    private Integer status;
    private String inviteCode;
    private String channelCode;
    private Long parentId;
    private Integer vipLevel;
    private Long vipExp;
    private Integer isTest;
    private Long groupId;
    private String avatar;
    private String email;
    private String phone;
    private String totpSecret;
    private Integer totpEnabled;
    private Integer makeupCards;
    private String kycStatus;
    private LocalDateTime createTime;
    private LocalDateTime updateTime;
}
