package com.gamenext.activity.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.gamenext.activity.entity.ActTaskClaim;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Mapper
public interface ActTaskClaimMapper extends BaseMapper<ActTaskClaim> {

    @Select("SELECT COALESCE(SUM(reward_amount), 0) FROM act_task_claim "
            + "WHERE task_id = #{taskId} AND create_time >= #{start} AND create_time < #{end}")
    BigDecimal sumRewardBetween(@Param("taskId") Long taskId,
                                @Param("start") LocalDateTime start,
                                @Param("end") LocalDateTime end);
}
