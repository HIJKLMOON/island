package com.anetar.island.modules.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

@ActiveProfiles("test")
@SpringBootTest
@AutoConfigureMockMvc
class AuthControllerTest {

    private static final String SEED_USERNAME = "admin";
    private static final String SEED_PASSWORD = "admin123";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    void loginWithSeededUserReturnsToken() throws Exception {
        mockMvc
            .perform(
                post("/auth/login")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(loginBody(SEED_USERNAME, SEED_PASSWORD))
            )
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.code").value(0))
            .andExpect(jsonPath("$.data.accessToken").isNotEmpty())
            .andExpect(jsonPath("$.data.tokenType").value("Bearer"))
            .andExpect(jsonPath("$.data.expiresIn").value(3600))
            .andExpect(jsonPath("$.data.user.username").value(SEED_USERNAME))
            .andExpect(jsonPath("$.data.user.password").doesNotExist());
    }

    @Test
    void loginWithWrongPasswordReturnsUnauthorized() throws Exception {
        mockMvc
            .perform(
                post("/auth/login")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(loginBody(SEED_USERNAME, "wrong-password"))
            )
            .andExpect(status().isUnauthorized())
            .andExpect(jsonPath("$.code").value(401))
            .andExpect(jsonPath("$.message").value("用户名或密码错误"));
    }

    @Test
    void loginWithUnknownUserReturnsUnauthorized() throws Exception {
        mockMvc
            .perform(
                post("/auth/login")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(loginBody("nobody", "whatever"))
            )
            .andExpect(status().isUnauthorized())
            .andExpect(jsonPath("$.code").value(401))
            .andExpect(jsonPath("$.message").value("用户名或密码错误"));
    }

    @Test
    void loginWithBlankUsernameReturnsBadRequest() throws Exception {
        mockMvc
            .perform(
                post("/auth/login")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(loginBody("", "admin123"))
            )
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.code").value(400));
    }

    @Test
    void meReturnsCurrentUser() throws Exception {
        String token = login(SEED_USERNAME, SEED_PASSWORD);
        mockMvc
            .perform(
                get("/auth/me").header(
                    HttpHeaders.AUTHORIZATION,
                    "Bearer " + token
                )
            )
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.code").value(0))
            .andExpect(jsonPath("$.data.username").value(SEED_USERNAME))
            .andExpect(jsonPath("$.data.nickname").value("管理员"));
    }

    @Test
    void meWithoutTokenReturnsUnauthorized() throws Exception {
        mockMvc
            .perform(get("/auth/me"))
            .andExpect(status().isUnauthorized())
            .andExpect(jsonPath("$.code").value(401))
            .andExpect(jsonPath("$.message").value("未提供访问令牌"));
    }

    @Test
    void meWithTamperedTokenReturnsUnauthorized() throws Exception {
        String token = login(SEED_USERNAME, SEED_PASSWORD);
        mockMvc
            .perform(
                get("/auth/me").header(
                    HttpHeaders.AUTHORIZATION,
                    "Bearer " + token + "x"
                )
            )
            .andExpect(status().isUnauthorized())
            .andExpect(jsonPath("$.code").value(401))
            .andExpect(jsonPath("$.message").value("访问令牌无效或已过期"));
    }

    @Test
    void loginWithDisabledUserReturnsForbidden() throws Exception {
        String username = "disabled_friend";
        String password = "friend123";

        mockMvc
            .perform(
                post("/auth/register")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(loginBody(username, password))
            )
            .andExpect(status().isOk());

        jdbcTemplate.update(
            "UPDATE sys_user SET status = 0 WHERE username = ?",
            username
        );

        mockMvc
            .perform(
                post("/auth/login")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(loginBody(username, password))
            )
            .andExpect(status().isForbidden())
            .andExpect(jsonPath("$.code").value(403))
            .andExpect(jsonPath("$.message").value("账号已被禁用"));
    }

    @Test
    void helloWithTokenReturnsMessage() throws Exception {
        String token = login(SEED_USERNAME, SEED_PASSWORD);
        mockMvc
            .perform(
                get("/hello").header(
                    HttpHeaders.AUTHORIZATION,
                    "Bearer " + token
                )
            )
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.code").value(0))
            .andExpect(jsonPath("$.data.message").value("Hello World! island"));
    }

    @Test
    void helloWithoutTokenReturnsUnauthorized() throws Exception {
        mockMvc
            .perform(get("/hello"))
            .andExpect(status().isUnauthorized())
            .andExpect(jsonPath("$.code").value(401));
    }

    @Test
    void registerCreatesUserThatCanLogin() throws Exception {
        String username = "new_friend";
        String password = "friend123";

        mockMvc
            .perform(
                post("/auth/register")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(
                        """
                        {"username":"%s","password":"%s","nickname":"新朋友"}
                        """.formatted(username, password)
                    )
            )
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.code").value(0))
            .andExpect(jsonPath("$.data.accessToken").isNotEmpty())
            .andExpect(jsonPath("$.data.user.username").value(username));

        String token = login(username, password);
        assertThat(token).isNotBlank();
    }

    @Test
    void registerWithExistingUsernameReturnsBadRequest() throws Exception {
        mockMvc
            .perform(
                post("/auth/register")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(loginBody(SEED_USERNAME, "another123"))
            )
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.code").value(400))
            .andExpect(jsonPath("$.message").value("用户名已存在"));
    }

    @Test
    void registerWithTooShortPasswordReturnsBadRequest() throws Exception {
        mockMvc
            .perform(
                post("/auth/register")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(loginBody("short_pwd", "123"))
            )
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.code").value(400))
            .andExpect(jsonPath("$.message").value("密码长度需为 6-64 个字符"));
    }

    private String login(String username, String password) throws Exception {
        MvcResult result = mockMvc
            .perform(
                post("/auth/login")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(loginBody(username, password))
            )
            .andExpect(status().isOk())
            .andReturn();
        String body = result
            .getResponse()
            .getContentAsString(StandardCharsets.UTF_8);
        return JsonPath.read(body, "$.data.accessToken");
    }

    private static String loginBody(String username, String password) {
        return """
        {"username":"%s","password":"%s"}
        """.formatted(username, password);
    }
}
