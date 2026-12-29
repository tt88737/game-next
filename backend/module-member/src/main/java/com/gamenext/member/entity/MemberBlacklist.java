package com.gamenext.member.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("member_blacklist")
public class MemberBlacklist {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long userId;

    private String username;

    private String blockType;

    private String reason;

    private Integer status;

    private LocalDateTime createdAt;
}
