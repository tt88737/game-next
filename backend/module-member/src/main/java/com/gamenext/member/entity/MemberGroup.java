package com.gamenext.member.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("member_group")
public class MemberGroup {

    @TableId(type = IdType.AUTO)
    private Long id;
    private String groupName;
    private String remark;
    private Integer sortOrder;
    private Integer status;
    private LocalDateTime createdAt;
}
