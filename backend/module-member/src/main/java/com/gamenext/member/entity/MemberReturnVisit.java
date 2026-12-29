package com.gamenext.member.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("member_return_visit")
public class MemberReturnVisit {

    @TableId(type = IdType.AUTO)
    private Long id;
    private Long userId;
    private String username;
    private String visitResult;
    private String remark;
    private String operatorName;
    private LocalDateTime createdAt;
}
