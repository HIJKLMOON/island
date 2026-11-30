package com.anetar.island.common.security;

import com.anetar.island.common.result.ApiResponse;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import org.springframework.http.MediaType;
import tools.jackson.databind.ObjectMapper;

/**
 * 安全过滤器链内无法使用 {@code @RestControllerAdvice}，需要在这里自行写出统一响应体。
 */
final class RestResponses {

    private RestResponses() {}

    static void writeJson(
        HttpServletResponse response,
        int status,
        ApiResponse<Void> body,
        ObjectMapper objectMapper
    ) throws IOException {
        response.setStatus(status);
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        objectMapper.writeValue(response.getOutputStream(), body);
    }
}
