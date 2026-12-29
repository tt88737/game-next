package com.gamenext.activity.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.gamenext.activity.entity.ActNewUserGift;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Update;

import java.time.LocalDateTime;

@Mapper
public interface ActNewUserGiftMapper extends BaseMapper<ActNewUserGift> {

    @Update("""
            UPDATE act_new_user_gift
            SET status = #{targetStatus},
                audit_by = #{auditBy},
                audit_time = #{now},
                remark = #{remark},
                update_time = #{now}
            WHERE id = #{id} AND status = 2
            """)
    int auditIfPending(@Param("id") Long id,
                       @Param("targetStatus") Integer targetStatus,
                       @Param("auditBy") String auditBy,
                       @Param("remark") String remark,
                       @Param("now") LocalDateTime now);

    @Update("""
            UPDATE act_new_user_gift
            SET status = 5,
                update_time = #{now}
            WHERE id = #{id} AND user_id = #{userId} AND status = 3
            """)
    int claimIfApproved(@Param("id") Long id,
                        @Param("userId") Long userId,
                        @Param("now") LocalDateTime now);
}
