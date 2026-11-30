package com.anetar.island;

import static org.assertj.core.api.Assertions.assertThat;

import com.anetar.island.common.result.ApiResponse;
import com.anetar.island.modules.hello.controller.HelloController;
import com.anetar.island.modules.hello.dto.response.HelloResponse;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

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
