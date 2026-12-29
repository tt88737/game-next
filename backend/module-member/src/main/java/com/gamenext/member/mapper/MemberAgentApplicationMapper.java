package com.gamenext.member.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.gamenext.member.entity.MemberAgentApplication;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Update;

import java.time.LocalDateTime;

@Mapper
public interface MemberAgentApplicationMapper extends BaseMapper<MemberAgentApplication> {

    @Update("""
            UPDATE member_agent_application
            SET status = #{targetStatus},
                audit_by = #{auditBy},
                audit_remark = #{auditRemark},
                audit_time = #{auditTime}
            WHERE id = #{id}
              AND status = 'PENDING'
            """)
    int auditPending(@Param("id") Long id,
                     @Param("targetStatus") String targetStatus,
                     @Param("auditBy") String auditBy,
                     @Param("auditRemark") String auditRemark,
                     @Param("auditTime") LocalDateTime auditTime);
}
