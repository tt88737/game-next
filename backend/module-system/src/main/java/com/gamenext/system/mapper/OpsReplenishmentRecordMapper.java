package com.gamenext.system.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.gamenext.system.entity.OpsReplenishmentRecord;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Mapper
public interface OpsReplenishmentRecordMapper extends BaseMapper<OpsReplenishmentRecord> {

    @Update("""
            UPDATE ops_replenishment_record
            SET status = #{newStatus},
                audit_by = #{auditBy},
                audit_remark = #{auditRemark},
                audit_time = #{auditTime}
            WHERE id = #{id} AND status = 'PENDING'
            """)
    int auditIfPending(@Param("id") Long id,
                       @Param("newStatus") String newStatus,
                       @Param("auditBy") String auditBy,
                       @Param("auditRemark") String auditRemark,
                       @Param("auditTime") LocalDateTime auditTime);

    @Select("SELECT COALESCE(SUM(amount), 0) FROM ops_replenishment_record WHERE status = 'APPROVED'")
    BigDecimal sumApprovedAmount();
}
