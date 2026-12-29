package com.gamenext.activity.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.gamenext.activity.entity.ActPiggyBank;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Mapper
public interface ActPiggyBankMapper extends BaseMapper<ActPiggyBank> {

    @Select("SELECT * FROM act_piggy_bank WHERE user_id = #{userId} FOR UPDATE")
    ActPiggyBank selectByUserIdForUpdate(@Param("userId") Long userId);

    @Update("""
            UPDATE act_piggy_bank
            SET saved_amount = saved_amount + #{delta},
                updated_at = #{now}
            WHERE user_id = #{userId}
            """)
    int addSavedAmount(@Param("userId") Long userId,
                       @Param("delta") BigDecimal delta,
                       @Param("now") LocalDateTime now);

    @Update("""
            UPDATE act_piggy_bank
            SET saved_amount = 0,
                total_claimed = total_claimed + #{claimAmount},
                updated_at = #{now}
            WHERE user_id = #{userId}
              AND saved_amount >= #{claimAmount}
            """)
    int claimAllSaved(@Param("userId") Long userId,
                      @Param("claimAmount") BigDecimal claimAmount,
                      @Param("now") LocalDateTime now);
}
