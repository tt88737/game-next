package com.gamenext.activity.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.gamenext.activity.entity.MallProduct;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Update;

import java.time.LocalDateTime;

@Mapper
public interface MallProductMapper extends BaseMapper<MallProduct> {

    @Update("""
            UPDATE mall_product
            SET stock = stock - #{qty},
                update_time = #{now}
            WHERE id = #{id} AND kind = 1 AND status = 0 AND stock >= #{qty}
            """)
    int deductStockIfSufficient(@Param("id") Long id,
                                @Param("qty") int qty,
                                @Param("now") LocalDateTime now);

    @Update("""
            UPDATE mall_product
            SET sold_num = sold_num + #{qty},
                update_time = #{now}
            WHERE id = #{id} AND kind = 2 AND status = 0 AND sold_num + #{qty} <= task_num
            """)
    int addSoldNumIfAvailable(@Param("id") Long id,
                              @Param("qty") int qty,
                              @Param("now") LocalDateTime now);

    @Update("""
            UPDATE mall_product
            SET status = 1,
                win_code = #{winCode},
                winner_user_id = #{winnerUserId},
                update_time = #{now}
            WHERE id = #{id} AND kind = 2 AND status = 0 AND sold_num >= task_num
            """)
    int markRaffleDrawnIfOpen(@Param("id") Long id,
                              @Param("winCode") String winCode,
                              @Param("winnerUserId") Long winnerUserId,
                              @Param("now") LocalDateTime now);
}
