package com.gamenext.activity.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("mall_score_ledger")
public class MallScoreLedger {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long userId;

    private String bizType;

    private String bizNo;

    private Long delta;

    private Long scoreAfter;

    private String remark;

    private LocalDateTime createTime;
}
