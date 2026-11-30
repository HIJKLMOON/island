package com.anetar.island.modules.hello.controller;

import com.anetar.island.common.result.ApiResponse;
import com.anetar.island.modules.hello.dto.response.HelloResponse;
import com.anetar.island.modules.hello.service.HelloService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/hello")
public class HelloController {

    private final HelloService helloService;

    public HelloController(HelloService helloService) {
        this.helloService = helloService;
    }

    @GetMapping
    public ApiResponse<HelloResponse> hello() {
        return ApiResponse.ok(new HelloResponse(helloService.hello()));
    }
}
