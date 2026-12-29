package com.gamenext.activity.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@TableName("act_championship")
public class ActChampionship {

    @TableId(type = IdType.AUTO)
    private Long id;

    private String title;

    private LocalDateTime startTime;

    private LocalDateTime endTime;

    private BigDecimal prizePool;

    private Integer status;

    private String rewardTiersJson;

    private Integer fillVirtualBots;

    private LocalDateTime createTime;
}
