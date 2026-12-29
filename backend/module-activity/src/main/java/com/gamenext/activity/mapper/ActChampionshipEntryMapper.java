package com.gamenext.activity.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.gamenext.activity.entity.ActChampionshipEntry;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Update;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Mapper
public interface ActChampionshipEntryMapper extends BaseMapper<ActChampionshipEntry> {

    @Update("""
            UPDATE act_championship_entry
            SET bet_amount = bet_amount + #{betAmount},
                update_time = #{now}
            WHERE user_id = #{userId}
              AND championship_id IN (
                  SELECT id FROM act_championship
                  WHERE status = 1 AND start_time <= #{now} AND end_time >= #{now}
              )
            """)
    int addBetAmountForActiveChampionships(@Param("userId") Long userId,
                                            @Param("betAmount") BigDecimal betAmount,
                                            @Param("now") LocalDateTime now);
}
