package com.gamenext.member.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.gamenext.member.entity.MemberUser;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

@Mapper
public interface MemberUserMapper extends BaseMapper<MemberUser> {

    @Select("SELECT * FROM member_user WHERE id = #{userId} FOR UPDATE")
    MemberUser selectByIdForUpdate(@Param("userId") Long userId);
}
