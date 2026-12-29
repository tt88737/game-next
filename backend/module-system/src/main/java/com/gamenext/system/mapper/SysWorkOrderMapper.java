package com.gamenext.system.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.gamenext.system.entity.SysWorkOrder;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Update;

import java.time.LocalDateTime;

@Mapper
public interface SysWorkOrderMapper extends BaseMapper<SysWorkOrder> {

    @Update("""
            UPDATE sys_work_order
            SET reply_content = #{replyContent},
                status = 1,
                reply_by = #{replyBy},
                reply_time = #{replyTime}
            WHERE id = #{id} AND status = 0
            """)
    int replyIfPending(@Param("id") Long id,
                       @Param("replyContent") String replyContent,
                       @Param("replyBy") String replyBy,
                       @Param("replyTime") LocalDateTime replyTime);
}
