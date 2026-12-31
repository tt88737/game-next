package com.gamenext.member.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.gamenext.member.dto.WakeupRadarItemVO;
import com.gamenext.member.entity.MemberUser;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Mapper
public interface MemberUserMapper extends BaseMapper<MemberUser> {

    @Select("SELECT * FROM member_user WHERE id = #{userId} FOR UPDATE")
    MemberUser selectByIdForUpdate(@Param("userId") Long userId);

    @Select("""
            <script>
            SELECT u.id AS userId,
                   u.account AS account,
                   u.nickname AS nickname,
                   u.vip_level AS vipLevel,
                   u.status AS status,
                   u.create_time AS createTime,
                   l.last_login_time AS lastLoginTime,
                   COALESCE(r.history_recharge, 0) AS historyRecharge,
                   COALESCE(w.balance, 0) AS balance
            FROM member_user u
            LEFT JOIN (
                SELECT user_id, MAX(created_at) AS last_login_time
                FROM member_login_log
                GROUP BY user_id
            ) l ON l.user_id = u.id
            LEFT JOIN (
                SELECT user_id, COALESCE(SUM(amount), 0) AS history_recharge
                FROM finance_recharge_order
                WHERE status = 1
                GROUP BY user_id
            ) r ON r.user_id = u.id
            LEFT JOIN finance_wallet w ON w.user_id = u.id
            WHERE u.is_test = 0
              AND COALESCE(l.last_login_time, u.create_time) &lt;= #{cutoffTime}
              <if test="onlyNeverRecharged != null and onlyNeverRecharged">
                AND COALESCE(r.history_recharge, 0) = 0
              </if>
              <if test="minHistoryRecharge != null">
                AND COALESCE(r.history_recharge, 0) &gt;= #{minHistoryRecharge}
              </if>
            ORDER BY COALESCE(r.history_recharge, 0) DESC,
                     COALESCE(l.last_login_time, u.create_time) ASC,
                     u.id DESC
            </script>
            """)
    IPage<WakeupRadarItemVO> selectWakeupRadarPage(
            Page<WakeupRadarItemVO> page,
            @Param("cutoffTime") LocalDateTime cutoffTime,
            @Param("onlyNeverRecharged") Boolean onlyNeverRecharged,
            @Param("minHistoryRecharge") BigDecimal minHistoryRecharge
    );

    @Insert("""
            INSERT INTO sys_site_message (user_id, title, content, is_read, create_time)
            VALUES (#{userId}, #{title}, #{content}, 0, #{createTime})
            """)
    int insertSiteMessage(@Param("userId") Long userId,
                          @Param("title") String title,
                          @Param("content") String content,
                          @Param("createTime") LocalDateTime createTime);

    @Update("""
            UPDATE member_user
            SET makeup_cards = makeup_cards + #{delta},
                update_time = #{updateTime}
            WHERE id = #{userId}
            """)
    int incrementMakeupCards(@Param("userId") Long userId,
                             @Param("delta") int delta,
                             @Param("updateTime") LocalDateTime updateTime);

    @Update("""
            UPDATE member_user
            SET makeup_cards = makeup_cards - 1,
                update_time = #{updateTime}
            WHERE id = #{userId} AND makeup_cards > 0
            """)
    int deductMakeupCardIfSufficient(@Param("userId") Long userId,
                                     @Param("updateTime") LocalDateTime updateTime);

    @Select("SELECT COALESCE(makeup_cards, 0) FROM member_user WHERE id = #{userId}")
    Integer selectMakeupCards(@Param("userId") Long userId);
}
