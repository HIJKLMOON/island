package com.anetar.island.modules.hello.service.impl;

import com.anetar.common.Friend;
import com.anetar.island.modules.hello.domain.HelloMessage;
import com.anetar.island.modules.hello.mapper.HelloMessageMapper;
import com.anetar.island.modules.hello.service.HelloService;
import org.springframework.stereotype.Service;

@Service
public class HelloServiceImpl implements HelloService {

    private static final long DEFAULT_MESSAGE_ID = 1L;

    private final HelloMessageMapper helloMessageMapper;
    private final Friend friend;

    public HelloServiceImpl(
        HelloMessageMapper helloMessageMapper,
        Friend friend
    ) {
        this.helloMessageMapper = helloMessageMapper;
        this.friend = friend;
    }

    @Override
    public String hello() {
        HelloMessage message = helloMessageMapper.findById(DEFAULT_MESSAGE_ID);
        String text = message == null ? "Hello World!" : message.getMessage();
        return text + " " + friend.getName();
    }
}
