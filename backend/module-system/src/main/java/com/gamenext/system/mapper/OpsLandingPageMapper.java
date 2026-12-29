package com.gamenext.system.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.gamenext.system.entity.OpsLandingPage;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Update;

@Mapper
public interface OpsLandingPageMapper extends BaseMapper<OpsLandingPage> {

    @Update("""
            UPDATE ops_landing_page
            SET pv_count = pv_count + 1
            WHERE page_code = #{pageCode}
              AND status = 1
            """)
    int incrementPvCount(@Param("pageCode") String pageCode);

    @Update("""
            UPDATE ops_landing_page
            SET click_count = click_count + 1
            WHERE page_code = #{pageCode}
              AND status = 1
            """)
    int incrementClickCount(@Param("pageCode") String pageCode);
}
