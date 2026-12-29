package com.gamenext.activity.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.gamenext.activity.entity.ActPddWheelProgress;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

@Mapper
public interface ActPddWheelProgressMapper extends BaseMapper<ActPddWheelProgress> {

    @Select("""
            SELECT *
            FROM act_pdd_wheel_progress
            WHERE user_id = #{userId}
            ORDER BY round_no DESC
            LIMIT 1
            FOR UPDATE
            """)
    ActPddWheelProgress selectLatestForUpdate(@Param("userId") Long userId);
}
