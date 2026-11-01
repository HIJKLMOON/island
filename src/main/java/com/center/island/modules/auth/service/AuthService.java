package com.center.island.modules.auth.service;

import com.center.island.modules.auth.dto.request.LoginRequest;
import com.center.island.modules.auth.dto.request.RegisterRequest;
import com.center.island.modules.auth.dto.response.CurrentUserResponse;
import com.center.island.modules.auth.dto.response.LoginResponse;
import org.springframework.security.oauth2.jwt.Jwt;

public interface AuthService {

    LoginResponse login(LoginRequest request);

    /** 注册成功后直接签发令牌，等同于登录。 */
    LoginResponse register(RegisterRequest request);

    CurrentUserResponse currentUser(Jwt jwt);
}
