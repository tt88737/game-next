package com.gamenext.system.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.gamenext.system.entity.OpsDomainPool;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Update;

@Mapper
public interface OpsDomainPoolMapper extends BaseMapper<OpsDomainPool> {

    @Update("""
            UPDATE ops_domain_pool
            SET is_primary = 0,
                status = 'STANDBY'
            WHERE domain_type = #{domainType}
              AND is_primary = 1
            """)
    int demotePrimaryByType(@Param("domainType") String domainType);

    @Update("""
            UPDATE ops_domain_pool
            SET is_primary = 1,
                status = 'ACTIVE'
            WHERE id = #{id}
            """)
    int promoteToPrimary(@Param("id") Long id);
}
