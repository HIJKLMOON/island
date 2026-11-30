package com.anetar.island.modules.hello.mapper;

import com.anetar.island.modules.hello.domain.HelloMessage;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

@Mapper
public interface HelloMessageMapper {
    HelloMessage findById(@Param("id") long id);
}
