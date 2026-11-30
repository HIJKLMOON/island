package com.anetar.island.modules.auth.controller;

import com.anetar.island.common.result.ApiResponse;
import com.anetar.island.modules.auth.dto.request.LoginRequest;
import com.anetar.island.modules.auth.dto.request.RegisterRequest;
import com.anetar.island.modules.auth.dto.response.CurrentUserResponse;
import com.anetar.island.modules.auth.dto.response.LoginResponse;
import com.anetar.island.modules.auth.service.AuthService;
import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/auth")
public class AuthController {

    private final AuthService authService;

    public AuthController(AuthService authService) {
        this.authService = authService;
    }

    @PostMapping("/login")
    public ApiResponse<LoginResponse> login(
        @Valid @RequestBody LoginRequest request
    ) {
        return ApiResponse.ok(authService.login(request));
    }

    @PostMapping("/register")
    public ApiResponse<LoginResponse> register(
        @Valid @RequestBody RegisterRequest request
    ) {
        return ApiResponse.ok(authService.register(request));
    }

    /** 需要携带 Bearer 令牌，用于验证鉴权链路。 */
    @GetMapping("/me")
    public ApiResponse<CurrentUserResponse> me(
        @AuthenticationPrincipal Jwt jwt
    ) {
        return ApiResponse.ok(authService.currentUser(jwt));
    }
}
