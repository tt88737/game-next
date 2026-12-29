package com.gamenext.game.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.gamenext.game.entity.GameThirdWalletBalance;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

@Mapper
public interface GameThirdWalletBalanceMapper extends BaseMapper<GameThirdWalletBalance> {

    @Select("""
            SELECT id, user_id, provider_code, balance, update_time
            FROM game_third_wallet_balance
            WHERE id = #{id}
            FOR UPDATE
            """)
    GameThirdWalletBalance selectByIdForUpdate(@Param("id") Long id);

    @Select("""
            SELECT id, user_id, provider_code, balance, update_time
            FROM game_third_wallet_balance
            WHERE user_id = #{userId}
              AND (#{providerCode} IS NULL OR #{providerCode} = '' OR provider_code = #{providerCode})
              AND balance > 0
            FOR UPDATE
            """)
    List<GameThirdWalletBalance> selectPositiveByUserForUpdate(@Param("userId") Long userId,
                                                              @Param("providerCode") String providerCode);

    @Update("""
            UPDATE game_third_wallet_balance
            SET balance = 0.0000, update_time = #{now}
            WHERE id = #{id} AND balance = #{expectedBalance} AND balance > 0
            """)
    int clearBalanceAtomically(@Param("id") Long id,
                               @Param("expectedBalance") BigDecimal expectedBalance,
                               @Param("now") LocalDateTime now);
}
