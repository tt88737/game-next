package com.gamenext.activity.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("mall_score_account")
public class MallScoreAccount {

    @TableId(type = IdType.INPUT)
    private Long userId;

    private Long score;

    private Long totalEarned;

    private LocalDateTime updateTime;
}
