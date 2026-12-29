package com.gamenext.game.mapper;

import com.gamenext.game.dto.H5BetHistoryVO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

@Mapper
public interface H5BetHistoryMapper {

    @Select("""
            <script>
            SELECT COUNT(*) FROM (
                <if test="type == 'ALL' or type == 'LOTTERY'">
                SELECT b.id
                FROM game_lottery_bet b
                WHERE b.user_id = #{userId}
                </if>
                <if test="type == 'ALL'">
                UNION ALL
                </if>
                <if test="type == 'ALL' or type == 'THIRD'">
                SELECT t.id
                FROM game_third_round t
                WHERE t.user_id = #{userId}
                </if>
            ) h
            </script>
            """)
    long countBetHistory(@Param("userId") Long userId, @Param("type") String type);

    @Select("""
            <script>
            SELECT h.id,
                   h.order_no,
                   h.game_type,
                   h.game_code,
                   h.game_name,
                   h.play_content,
                   h.bet_amount,
                   h.win_amount,
                   h.status,
                   h.create_time
            FROM (
                <if test="type == 'ALL' or type == 'LOTTERY'">
                SELECT b.id,
                       b.order_no,
                       'LOTTERY' AS game_type,
                       b.game_kind AS game_code,
                       b.game_kind AS game_name,
                       CONCAT(b.play_code, ':', b.bet_content) AS play_content,
                       b.bet_amount,
                       b.win_amount,
                       b.status,
                       b.create_time
                FROM game_lottery_bet b
                WHERE b.user_id = #{userId}
                </if>
                <if test="type == 'ALL'">
                UNION ALL
                </if>
                <if test="type == 'ALL' or type == 'THIRD'">
                SELECT t.id,
                       t.round_order_no AS order_no,
                       'THIRD' AS game_type,
                       t.game_code,
                       COALESCE(c.game_name, t.game_code) AS game_name,
                       t.provider_code AS play_content,
                       t.bet_amount,
                       t.win_amount,
                       t.status,
                       t.create_time
                FROM game_third_round t
                LEFT JOIN game_third_catalog c ON c.game_code = t.game_code
                WHERE t.user_id = #{userId}
                </if>
            ) h
            ORDER BY h.create_time DESC, h.id DESC
            LIMIT #{limit} OFFSET #{offset}
            </script>
            """)
    List<H5BetHistoryVO> selectBetHistoryPage(@Param("userId") Long userId,
                                              @Param("type") String type,
                                              @Param("offset") long offset,
                                              @Param("limit") long limit);
}
