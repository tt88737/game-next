package com.gamenext.activity.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.gamenext.activity.entity.MallOrder;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Update;

import java.time.LocalDateTime;

@Mapper
public interface MallOrderMapper extends BaseMapper<MallOrder> {

    @Update("""
            UPDATE mall_order
            SET status = 1,
                update_time = #{now}
            WHERE id = #{id} AND kind = 1 AND status = 0
            """)
    int shipIfPending(@Param("id") Long id,
                      @Param("now") LocalDateTime now);

    @Update("""
            UPDATE mall_order
            SET status = #{status},
                update_time = #{now}
            WHERE id = #{id} AND kind = 2 AND status = 0
            """)
    int settleRaffleOrder(@Param("id") Long id,
                          @Param("status") int status,
                          @Param("now") LocalDateTime now);
}
