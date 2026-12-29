package com.gamenext.game.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.gamenext.game.entity.GameLotteryIssue;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Update;

import java.time.LocalDateTime;

@Mapper
public interface GameLotteryIssueMapper extends BaseMapper<GameLotteryIssue> {

    @Update("""
            UPDATE game_lottery_issue
            SET status = 1
            WHERE status = 0 AND close_time <= #{now} AND draw_time > #{now}
            """)
    int closeDueIssues(@Param("now") LocalDateTime now);

    @Update("""
            UPDATE game_lottery_issue
            SET status = 2,
                draw_result = #{drawResult},
                draw_detail_json = #{drawDetailJson}
            WHERE id = #{id} AND status IN (0, 1)
            """)
    int claimForDraw(@Param("id") Long id,
                     @Param("drawResult") String drawResult,
                     @Param("drawDetailJson") String drawDetailJson);
}
