package com.gamenext.member.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.gamenext.member.entity.MemberLoginLog;
import lombok.Data;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;

@Mapper
public interface MemberLoginLogMapper extends BaseMapper<MemberLoginLog> {

    @Select("""
            <script>
            SELECT user_id AS userId, MAX(created_at) AS lastLoginTime
            FROM member_login_log
            WHERE login_status = 'SUCCESS'
              AND user_id IN
              <foreach collection="userIds" item="uid" open="(" separator="," close=")">
                #{uid}
              </foreach>
            GROUP BY user_id
            </script>
            """)
    List<UserLastLoginRow> batchLastLoginTime(@Param("userIds") Collection<Long> userIds);

    @Data
    class UserLastLoginRow {
        private Long userId;
        private LocalDateTime lastLoginTime;
    }
}
