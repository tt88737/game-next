package com.gamenext.system.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.gamenext.system.entity.OpsAppDownload;
import lombok.Data;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.math.BigDecimal;
import java.util.List;

@Mapper
public interface OpsAppDownloadMapper extends BaseMapper<OpsAppDownload> {

    @Data
    class ChannelDownloadRow {
        private String channelCode;
        private Long downloadCount;
    }

    @Data
    class ChannelRechargeEffectRow {
        private String channelCode;
        private Long firstRechargeUsers;
        private BigDecimal firstRechargeAmount;
        private Long repeatRechargeUsers;
        private BigDecimal repeatRechargeAmount;
        private BigDecimal totalRechargeAmount;
    }

    @Data
    class ChannelWithdrawRow {
        private String channelCode;
        private BigDecimal withdrawTotal;
    }

    @Update("""
            UPDATE ops_app_download
            SET download_count = download_count + 1
            WHERE id = #{id}
              AND status = 1
            """)
    int incrementDownloadCount(@Param("id") Long id);

    @Select("""
            SELECT channel_code AS channelCode,
                   COALESCE(SUM(download_count), 0) AS downloadCount
            FROM ops_app_download
            WHERE channel_code IS NOT NULL AND channel_code <> ''
            GROUP BY channel_code
            """)
    List<ChannelDownloadRow> sumDownloadsByChannel();

    /**
     * 按渠道聚合首充与复充人数及金额（兼容 MySQL 8 与 H2 MODE=MySQL）。
     */
    @Select("""
            SELECT
                t.channel_code AS channelCode,
                COUNT(CASE WHEN t.cnt >= 1 THEN 1 END) AS firstRechargeUsers,
                COALESCE(SUM(t.first_amount), 0) AS firstRechargeAmount,
                COUNT(CASE WHEN t.cnt >= 2 THEN 1 END) AS repeatRechargeUsers,
                COALESCE(SUM(t.total_amount - t.first_amount), 0) AS repeatRechargeAmount,
                COALESCE(SUM(t.total_amount), 0) AS totalRechargeAmount
            FROM (
                SELECT
                    u.channel_code AS channel_code,
                    r.user_id AS user_id,
                    COUNT(*) AS cnt,
                    SUM(r.amount) AS total_amount,
                    SUM(CASE WHEN r.id = f.first_id THEN r.amount ELSE 0 END) AS first_amount
                FROM finance_recharge_order r
                INNER JOIN member_user u ON r.user_id = u.id
                INNER JOIN (
                    SELECT user_id, MIN(id) AS first_id
                    FROM finance_recharge_order
                    WHERE status = 1
                    GROUP BY user_id
                ) f ON r.user_id = f.user_id
                WHERE r.status = 1
                  AND u.channel_code IS NOT NULL
                  AND u.channel_code <> ''
                GROUP BY u.channel_code, r.user_id, f.first_id
            ) t
            GROUP BY t.channel_code
            """)
    List<ChannelRechargeEffectRow> aggregateRechargeEffectByChannel();

    @Select("""
            SELECT u.channel_code AS channelCode,
                   COALESCE(SUM(w.amount), 0) AS withdrawTotal
            FROM finance_withdraw_order w
            INNER JOIN member_user u ON w.user_id = u.id
            WHERE w.status = 1
              AND u.channel_code IS NOT NULL
              AND u.channel_code <> ''
            GROUP BY u.channel_code
            """)
    List<ChannelWithdrawRow> sumWithdrawByChannel();
}
