package com.center.island;

import com.center.island.common.result.ApiResponse;
import com.center.island.modules.hello.controller.HelloController;
import com.center.island.modules.hello.dto.response.HelloResponse;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

import static org.assertj.core.api.Assertions.assertThat;

@ActiveProfiles("test")
@SpringBootTest
class IslandApplicationTest {

    @Autowired
    private HelloController helloController;

    @Test
    void contextLoadsAndReadsMessageFromDatabase() {
        ApiResponse<HelloResponse> response = helloController.hello();
        assertThat(response.code()).isZero();
        assertThat(response.data().message()).isEqualTo("Hello World! island");
    }
}
