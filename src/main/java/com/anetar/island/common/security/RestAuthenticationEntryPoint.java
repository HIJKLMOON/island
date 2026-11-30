package com.anetar.island.common.security;

import com.anetar.island.common.result.ApiResponse;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;

/**
 * 未认证（缺少或无效令牌）时返回统一 JSON，而不是默认的空 401。
 */
@Component
public class RestAuthenticationEntryPoint implements AuthenticationEntryPoint {

    private final ObjectMapper objectMapper;

    public RestAuthenticationEntryPoint(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    @Override
    public void commence(
        HttpServletRequest request,
        HttpServletResponse response,
        AuthenticationException authException
    ) throws IOException {
        String authorization = request.getHeader(HttpHeaders.AUTHORIZATION);
        String message =
            authorization == null || authorization.isBlank()
                ? "未提供访问令牌"
                : "访问令牌无效或已过期";
        response.setHeader(HttpHeaders.WWW_AUTHENTICATE, "Bearer");
        RestResponses.writeJson(
            response,
            HttpStatus.UNAUTHORIZED.value(),
            ApiResponse.fail(401, message),
            objectMapper
        );
    }
}
