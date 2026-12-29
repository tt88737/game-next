package com.gamenext.activity.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.gamenext.activity.entity.ActGiftCode;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Update;

import java.time.LocalDateTime;

@Mapper
public interface ActGiftCodeMapper extends BaseMapper<ActGiftCode> {

    @Update("""
            UPDATE act_gift_code
            SET remaining_count = remaining_count - 1
            WHERE id = #{id}
              AND status = 1
              AND remaining_count > 0
              AND expire_time > #{now}
            """)
    int decrementRemainingIfAvailable(@Param("id") Long id, @Param("now") LocalDateTime now);
}
