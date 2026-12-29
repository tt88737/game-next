package com.gamenext.system.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.gamenext.system.entity.OpsChannel;
import lombok.Data;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.math.BigDecimal;
import java.util.List;

@Mapper
public interface OpsChannelMapper extends BaseMapper<OpsChannel> {

    @Data
    class ChannelRegisterRow {
        private String channelCode;
        private Long registerCount;
    }

    @Data
    class ChannelRechargeRow {
        private String channelCode;
        private BigDecimal rechargeTotal;
    }

    @Select("""
            SELECT channel_code AS channelCode, COUNT(*) AS registerCount
            FROM member_user
            WHERE channel_code IS NOT NULL AND channel_code <> ''
            GROUP BY channel_code
            """)
    List<ChannelRegisterRow> countRegistersByChannel();

    @Select("""
            SELECT u.channel_code AS channelCode, COALESCE(SUM(r.amount), 0) AS rechargeTotal
            FROM finance_recharge_order r
            INNER JOIN member_user u ON r.user_id = u.id
            WHERE r.status = 1 AND u.channel_code IS NOT NULL AND u.channel_code <> ''
            GROUP BY u.channel_code
            """)
    List<ChannelRechargeRow> sumRechargeByChannel();

    @Select("SELECT COUNT(*) FROM member_user WHERE channel_code = #{channelCode}")
    long countMembersByChannelCode(@Param("channelCode") String channelCode);
}
