package com.center.island.common.config;

import com.center.common.Friend;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class FriendConfig {

    @Bean
    public Friend friend() {
        return new Friend("island");
    }
}
