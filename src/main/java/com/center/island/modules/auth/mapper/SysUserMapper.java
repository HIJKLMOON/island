package com.center.island.modules.auth.mapper;

import com.center.island.modules.auth.domain.SysUser;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

@Mapper
public interface SysUserMapper {

    SysUser findByUsername(@Param("username") String username);

    /** 插入后回填自增主键到 {@code user.id}。 */
    int insert(SysUser user);
}
