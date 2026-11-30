# island 登录功能实现步骤

本文记录在 `island` 中实现「用户名密码登录 + JWT 鉴权」的完整过程，可作为后续新增受保护接口的参考。

## 0. 目标与选型

| 项         | 结论                                                                 |
| ---------- | -------------------------------------------------------------------- |
| 认证方式   | 无状态 JWT，`Authorization: Bearer <token>`                          |
| 技术栈     | Spring Security 7 + OAuth2 Resource Server（Nimbus）                 |
| 签名算法   | HS256 对称密钥，密钥来自配置 / 环境变量                              |
| 密码存储   | BCrypt（`BCryptPasswordEncoder`）                                    |
| 令牌有效期 | 1 小时                                                               |
| 需鉴权范围 | 除 `/auth/login`、`/auth/register` 外全部接口（含示例接口 `/hello`） |
| 依赖版本   | 全部由 Spring Boot BOM 管理，不在版本目录里写死版本号                |

> 选择 Spring Security 而不是手写 jjwt + 拦截器，原因是：依赖版本可被 BOM 统一管理，令牌解析/过期/签名校验由框架完成，后续加角色权限有现成扩展点。

---

## 1. 添加依赖

### 1.1 `gradle/libs.versions.toml`

在 `[libraries]` 中按现有风格（starter 用 `version.ref = "spring-boot"`）追加：

```toml
spring-boot-starter-validation = { module = "org.springframework.boot:spring-boot-starter-validation", version.ref = "spring-boot" }
spring-boot-starter-security = { module = "org.springframework.boot:spring-boot-starter-security", version.ref = "spring-boot" }
spring-boot-starter-oauth2-resource-server = { module = "org.springframework.boot:spring-boot-starter-oauth2-resource-server", version.ref = "spring-boot" }
spring-boot-webmvc-test = { module = "org.springframework.boot:spring-boot-webmvc-test", version.ref = "spring-boot" }
```

### 1.2 `apps/island/build.gradle.kts`

```kotlin
    implementation(platform(libs.spring.boot.bom))
    implementation(libs.spring.boot.starter.webmvc)
    implementation(libs.spring.boot.starter.validation)
    implementation(libs.spring.boot.starter.flyway)

    // 认证：Spring Security + JWT（Nimbus，版本由 BOM 管理）
    implementation(libs.spring.boot.starter.security)
    implementation(libs.spring.boot.starter.oauth2.resource.server)

    // 测试
    testImplementation(libs.spring.boot.starter.test)
    testImplementation(libs.spring.boot.webmvc.test)
```

注意两点（Spring Boot 4 的变化）：

- `spring-boot-starter-oauth2-resource-server` 会带入 `spring-security-oauth2-jose`，`NimbusJwtEncoder` / `NimbusJwtDecoder` 就在其中。
- `@AutoConfigureMockMvc` 已从 `spring-boot-test-autoconfigure` 移到独立模块 `spring-boot-webmvc-test`，包名为 `org.springframework.boot.webmvc.test.autoconfigure`，**必须单独声明依赖**。

---

## 2. 增加 JWT 配置

`src/main/resources/application.yml`：

```yaml
island:
    security:
        jwt:
            # HS256 对称密钥，至少 32 字节；生产环境务必通过 ISLAND_JWT_SECRET 覆盖。
            secret: ${ISLAND_JWT_SECRET:island-dev-only-secret-change-me-in-production}
            issuer: island
            # 访问令牌有效期
            ttl: 1h
```

`src/main/java/com/center/island/common/security/JwtProperties.java` 用 record + 构造器校验做配置绑定：

```java
@ConfigurationProperties(prefix = "island.security.jwt")
public record JwtProperties(String secret, String issuer, Duration ttl) {

    /** HS256 要求密钥长度不低于 256 位。 */
    private static final int MIN_SECRET_BYTES = 32;

    public JwtProperties {
        if (secret == null || secret.getBytes(StandardCharsets.UTF_8).length < MIN_SECRET_BYTES) {
            throw new IllegalArgumentException("island.security.jwt.secret 至少需要 " + MIN_SECRET_BYTES + " 字节...");
        }
        issuer = (issuer == null || issuer.isBlank()) ? "island" : issuer;
        ttl = (ttl == null || ttl.isZero() || ttl.isNegative()) ? Duration.ofHours(1) : ttl;
    }
}
```

在 `SecurityConfig` 上用 `@EnableConfigurationProperties(JwtProperties.class)` 注册（项目未开启 `@ConfigurationPropertiesScan`）。

---

## 3. 建立用户表（Flyway）

不修改已执行的 `V1`，新增 `src/main/resources/db/migration/V2__init_sys_user.sql`（H2 `MODE=MySQL` 与 MySQL 都兼容）：

```sql
CREATE TABLE sys_user (
    id         BIGINT       NOT NULL AUTO_INCREMENT,
    username   VARCHAR(64)  NOT NULL,
    -- BCrypt 哈希固定 60 字符，留出余量以便后续更换算法
    password   VARCHAR(100) NOT NULL,
    nickname   VARCHAR(64),
    -- 1 启用，0 禁用
    status     TINYINT      NOT NULL DEFAULT 1,
    created_at TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    CONSTRAINT uk_sys_user_username UNIQUE (username)
);

-- 演示账号：admin / admin123，仅用于本地开发，上线前请修改密码或删除
INSERT INTO sys_user (username, password, nickname)
VALUES ('admin', '$2a$10$dtjfCqW8VT4K8FMYIAq7Fu1rIq2iHfLgPpS8MzmFATXwgY2/a13A.', '管理员');
```

几个细节：

- 表名用 `sys_user`，避免与 H2 的保留字 `USER` 冲突。
- 密码列长度 100 而不是 60，方便将来换算法。
- 演示账号的哈希不能手写，需用项目自身的编码器生成。可以临时用 `jshell` 调 `BCrypt.hashpw("admin123", BCrypt.gensalt())`（`spring-security-crypto` jar 即可，无其他依赖），再用 `BCrypt.checkpw` 复核。
- 已有的 `./data/island.mv.db` 无需删除，启动时 Flyway 自动执行 V2。

---

## 4. 安全基础设施（`common/security/`）

### 4.1 `SecurityConfig`

```java
@Configuration
@EnableConfigurationProperties(JwtProperties.class)
public class SecurityConfig {

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    @Bean
    public JwtDecoder jwtDecoder(JwtProperties properties) {
        NimbusJwtDecoder decoder = NimbusJwtDecoder.withSecretKey(secretKey(properties))
                .macAlgorithm(MacAlgorithm.HS256)
                .build();
        // 校验 iss 与 exp
        decoder.setJwtValidator(JwtValidators.createDefaultWithIssuer(properties.issuer()));
        return decoder;
    }

    @Bean
    public JwtEncoder jwtEncoder(JwtProperties properties) {
        return NimbusJwtEncoder.withSecretKey(secretKey(properties))
                .algorithm(MacAlgorithm.HS256)
                .build();
    }

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http,
                                                   RestAuthenticationEntryPoint authenticationEntryPoint,
                                                   RestAccessDeniedHandler accessDeniedHandler) throws Exception {
        http
                .csrf(AbstractHttpConfigurer::disable)
                .formLogin(AbstractHttpConfigurer::disable)
                .httpBasic(AbstractHttpConfigurer::disable)
                .logout(AbstractHttpConfigurer::disable)
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(authorize -> authorize
                        .requestMatchers("/auth/login", "/auth/register").permitAll()
                        .anyRequest().authenticated())
                .oauth2ResourceServer(resourceServer -> resourceServer
                        .jwt(Customizer.withDefaults())
                        .authenticationEntryPoint(authenticationEntryPoint)
                        .accessDeniedHandler(accessDeniedHandler));
        return http.build();
    }

    private static SecretKey secretKey(JwtProperties properties) {
        return new SecretKeySpec(properties.secret().getBytes(StandardCharsets.UTF_8), "HmacSHA256");
    }
}
```

要点：

- 自定义了 `JwtDecoder` / `JwtEncoder`，Boot 的自动配置会退让，无需配置 `spring.security.oauth2.resourceserver.*`。
- 资源服务器默认按 `scope` 声明生成权限；本项目不使用角色，只要 `authenticated()` 即可放行。
- 401/403 必须挂在 `oauth2ResourceServer(...)` 上，否则过滤器链内的认证失败不会走 `@RestControllerAdvice`。

### 4.2 统一 401 / 403 响应

`RestAuthenticationEntryPoint`、`RestAccessDeniedHandler` 负责在过滤器层写出 `ApiResponse`，共用 `RestResponses`：

```java
static void writeJson(HttpServletResponse response, int status, ApiResponse<Void> body,
                      ObjectMapper objectMapper) throws IOException {
    response.setStatus(status);
    response.setContentType(MediaType.APPLICATION_JSON_VALUE);
    response.setCharacterEncoding(StandardCharsets.UTF_8.name());
    objectMapper.writeValue(response.getOutputStream(), body);
}
```

- 未带令牌与令牌无效给出不同提示（`未提供访问令牌` / `访问令牌无效或已过期`），并补 `WWW-Authenticate: Bearer` 头。
- **Spring Boot 4 使用 Jackson 3**，`ObjectMapper` 的包名是 `tools.jackson.databind.ObjectMapper`（不是 `com.fasterxml.jackson.databind`），其 `JacksonException` 是非受检异常。

### 4.3 `JwtTokenService`

只负责签发，不依赖业务模块（参数是散装字段，避免 `common` 依赖 `modules`）：

```java
public IssuedToken issue(Long userId, String username, String nickname) {
    Instant issuedAt = Instant.now();
    JwtClaimsSet.Builder claims = JwtClaimsSet.builder()
            .issuer(properties.issuer())
            .subject(username)
            .issuedAt(issuedAt)
            .expiresAt(issuedAt.plus(properties.ttl()))
            .id(UUID.randomUUID().toString())
            .claim(CLAIM_USER_ID, userId);
    if (nickname != null && !nickname.isBlank()) {
        claims.claim(CLAIM_NICKNAME, nickname);
    }
    String token = jwtEncoder.encode(JwtEncoderParameters.from(claims.build())).getTokenValue();
    return new IssuedToken(token, properties.ttl().toSeconds());
}
```

载荷约定：`sub` = 用户名，`uid` = 用户 id，`nickname` = 昵称（非空才写入）。

---

## 5. 认证模块（`modules/auth/`）

按 `hello` 模块的分层照搬：

```text
modules/auth/
├── controller/AuthController.java          POST /auth/login、POST /auth/register、GET /auth/me
├── service/AuthService.java
├── service/impl/AuthServiceImpl.java
├── mapper/SysUserMapper.java               findByUsername / insert
├── domain/SysUser.java                     普通 getter/setter 类
└── dto/
    ├── request/LoginRequest.java           record + jakarta.validation 注解
    ├── request/RegisterRequest.java
    ├── response/LoginResponse.java
    └── response/CurrentUserResponse.java
```

配套 `src/main/resources/mapper/auth/SysUserMapper.xml`（`mapper/**/*.xml` 已由 `mybatis.mapper-locations` 覆盖）：

```xml
<select id="findByUsername" resultType="com.anetar.island.modules.auth.domain.SysUser">
    SELECT <include refid="columns"/>
    FROM sys_user
    WHERE username = #{username}
</select>

<insert id="insert" parameterType="com.anetar.island.modules.auth.domain.SysUser"
        useGeneratedKeys="true" keyProperty="id">
    INSERT INTO sys_user (username, password, nickname, status)
    VALUES (#{username}, #{password}, #{nickname}, #{status})
</insert>
```

`map-underscore-to-camel-case: true` 已开启，`created_at`、`updated_at` 无需别名。`useGeneratedKeys` 在 H2 与 MySQL 下都能回填自增主键。

### 5.1 Service 逻辑

```java
@Override
public LoginResponse login(LoginRequest request) {
    SysUser user = sysUserMapper.findByUsername(request.username().trim());
    // 用户不存在与密码错误返回同样的提示，避免用户名枚举
    if (user == null || !passwordEncoder.matches(request.password(), user.getPassword())) {
        throw new BadCredentialsException("用户名或密码错误");
    }
    if (!Integer.valueOf(STATUS_ENABLED).equals(user.getStatus())) {
        throw new DisabledException("账号已被禁用");
    }
    return issueToken(user);
}

@Override
public LoginResponse register(RegisterRequest request) {
    String username = request.username().trim();
    if (sysUserMapper.findByUsername(username) != null) {
        throw new IllegalArgumentException("用户名已存在");
    }
    SysUser user = new SysUser();
    user.setUsername(username);
    user.setPassword(passwordEncoder.encode(request.password()));
    user.setNickname(normalizeNickname(request.nickname()));   // 空白 → null
    user.setStatus(STATUS_ENABLED);
    sysUserMapper.insert(user);
    return issueToken(user);                                   // 注册后直接登录
}
```

### 5.2 Controller

```java
@RestController
@RequestMapping("/auth")
public class AuthController {

    @PostMapping("/login")
    public ApiResponse<LoginResponse> login(@Valid @RequestBody LoginRequest request) {
        return ApiResponse.ok(authService.login(request));
    }

    @PostMapping("/register")
    public ApiResponse<LoginResponse> register(@Valid @RequestBody RegisterRequest request) {
        return ApiResponse.ok(authService.register(request));
    }

    @GetMapping("/me")
    public ApiResponse<CurrentUserResponse> me(@AuthenticationPrincipal Jwt jwt) {
        return ApiResponse.ok(authService.currentUser(jwt));
    }
}
```

`@AuthenticationPrincipal Jwt jwt` 能拿到 `JwtAuthenticationToken` 里的 `Jwt`，`/auth/me` 直接读令牌声明，不再查库。

---

## 6. 统一异常处理

`common/exception/GlobalExceptionHandler` 增加（原本只有 `IllegalArgumentException` 与兜底 `Exception`）：

| 异常                              | HTTP | message                             |
| --------------------------------- | ---- | ----------------------------------- |
| `MethodArgumentNotValidException` | 400  | 首个字段校验提示                    |
| `HttpMessageNotReadableException` | 400  | 请求体格式错误                      |
| `DisabledException`               | 403  | 账号已被禁用                        |
| `AuthenticationException`         | 401  | 异常自带信息（如 用户名或密码错误） |

Spring 会按最具体的异常类型匹配，`DisabledException` 虽然继承 `AuthenticationException`，仍会被优先命中。

---

## 7. 测试

`src/test/java/com/center/island/modules/auth/AuthControllerTest.java`，注解组合：

```java
@ActiveProfiles("test")          // H2 内存库 + Flyway，自动带出 V2 与演示账号
@SpringBootTest
@AutoConfigureMockMvc           // org.springframework.boot.webmvc.test.autoconfigure
```

覆盖的用例：

- 登录成功：`code = 0`、`tokenType = Bearer`、`expiresIn = 3600`、不返回密码字段
- 密码错误 / 用户不存在：401「用户名或密码错误」
- 空用户名：400
- 禁用账号（测试里用 `JdbcTemplate` 把 `status` 改成 0）：403「账号已被禁用」
- `/auth/me`：带令牌 200；无令牌 401「未提供访问令牌」；篡改令牌 401「访问令牌无效或已过期」
- `/hello`：无令牌 401，带令牌 200
- 注册：成功后可登录；重名 400；弱密码 400

`/hello` 现在需要令牌，原有的 `IslandApplicationTest` 直接调用 Controller，不经过过滤器链，因此不受影响。

---

## 8. 更新文档

`apps/island/README.md`：

- 技术栈补充 Spring Security 7
- 目录结构补充 `common/security/` 与 `modules/auth/`
- 「运行」改为先登录再带令牌调用
- 新增「认证」章节：接口表、请求体、错误码、配置项、无状态令牌的失效限制

---

## 9. 验证

```sh
./gradlew :island:test        # 13 个认证用例 + 原有 1 个
./gradlew :island:build       # 含 bootJar
```

真实启动冒烟（用非默认端口避免占用）：

```sh
./gradlew :island:bootRun --args='--server.port=18080'

curl -X POST http://localhost:18080/auth/login \
  -H 'Content-Type: application/json' \
  -d '{"username":"admin","password":"admin123"}'

curl http://localhost:18080/hello        -H 'Authorization: Bearer <token>'   # 200
curl http://localhost:18080/auth/me      -H 'Authorization: Bearer <token>'   # 200
curl http://localhost:18080/hello                                            # 401 未提供访问令牌
```

---

## 10. 已知边界

- 无刷新令牌、无登出接口；JWT 无状态，改密码/禁用账号后旧令牌在过期前仍有效，需要即时失效要加黑名单或缩短 `ttl`。
- 无登录失败次数限制、无验证码。
- HS256 单密钥适合单体服务；多服务校验时应换成 RS256。
- 注册的「用户名已存在」是「先查再插」，并发下可能撞唯一索引而返回 500，需要时补 `DuplicateKeyException` 处理。

---

## 11. 新增一个受保护接口（模板）

### 11.1 默认就是受保护的

`SecurityConfig` 采用的是「白名单放行 + 其余全部认证」：

```java
.authorizeHttpRequests(authorize -> authorize
        .requestMatchers("/auth/login", "/auth/register").permitAll()
        .anyRequest().authenticated())
```

所以新增 `GET /notes`、`POST /notes` 这类接口**不需要改安全配置**，写完就是受保护的。

只有确实需要匿名访问时，才把路径加入白名单（尽量精确到方法与路径）：

```java
.requestMatchers(HttpMethod.GET, "/notes/public").permitAll()
```

### 11.2 怎么拿到当前登录用户

令牌里已有 `sub`（用户名）、`uid`（用户 id）、`nickname`（昵称）。按需要的粒度选一种：

**只要用户名**——`jwt.getSubject()`：

```java
@GetMapping("/notes")
public ApiResponse<List<NoteResponse>> list(@AuthenticationPrincipal Jwt jwt) {
    return ApiResponse.ok(noteService.listByOwner(jwt.getSubject()));
}
```

**需要用户 id**——读 `uid` 声明（数字可能被反序列化成 `Integer`/`Long`，统一按 `Number` 处理）：

```java
Object uid = jwt.getClaim(JwtTokenService.CLAIM_USER_ID);
Long userId = uid instanceof Number number ? number.longValue() : null;
```

**需要昵称或最新资料**——令牌里只是登录时的快照，用 `SysUserMapper.findByUsername(jwt.getSubject())` 回库查（`/auth/me` 目前直接读声明，不查库）。

> 身份只能来自令牌。不要从请求体或查询参数里接收 `userId` 当作当前用户，否则等于绕过鉴权。

如果多个接口都要取用户，可以再抽象一层（当前**未**实现，按需再加）：

```java
public record CurrentUser(Long id, String username, String nickname) { }
// 配合 HandlerMethodArgumentResolver，在 Controller 里写 @CurrentUser CurrentUser user
```

### 11.3 分层骨架

以 `notes` 为例，复制 `auth` 的分层即可：

```text
modules/notes/
├── controller/NoteController.java
├── service/NoteService.java
├── service/impl/NoteServiceImpl.java
├── mapper/NoteMapper.java
├── domain/Note.java
└── dto/
    ├── request/CreateNoteRequest.java
    └── response/NoteResponse.java

src/main/resources/mapper/notes/NoteMapper.xml
src/main/resources/db/migration/V3__init_note.sql
```

Controller 沿用现有风格（统一 `ApiResponse`、请求体加 `@Valid`）：

```java
@RestController
@RequestMapping("/notes")
public class NoteController {

    private final NoteService noteService;

    public NoteController(NoteService noteService) {
        this.noteService = noteService;
    }

    @PostMapping
    public ApiResponse<NoteResponse> create(@Valid @RequestBody CreateNoteRequest request,
                                             @AuthenticationPrincipal Jwt jwt) {
        return ApiResponse.ok(noteService.create(request, jwt.getSubject()));
    }
}
```

业务异常沿用现有约定，不必新增异常类型：

| 场景                | 写法                                            | 返回 |
| ------------------- | ----------------------------------------------- | ---- |
| 参数 / 业务校验失败 | `throw new IllegalArgumentException("...")`     | 400  |
| 未登录、令牌无效    | 由过滤器链处理                                  | 401  |
| 已登录但无权限      | 抛 `AccessDeniedException`，或用 `hasRole` 拦截 | 403  |

### 11.4 测试模板

在任意 `@ActiveProfiles("test") + @SpringBootTest + @AutoConfigureMockMvc` 的测试类里，复用 `AuthControllerTest` 的 `login(...)` 辅助方法拿令牌：

```java
@Test
void newEndpointRequiresToken() throws Exception {
    mockMvc.perform(get("/notes"))
            .andExpect(status().isUnauthorized())
            .andExpect(jsonPath("$.code").value(401));
}

@Test
void newEndpointWorksWithToken() throws Exception {
    String token = login("admin", "admin123");
    mockMvc.perform(get("/notes").header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.code").value(0));
}
```

> 所有 `@SpringBootTest` 共用同一个 H2 内存库（`DB_CLOSE_DELAY=-1`），造数时用独占的用户名 / 主键，避免测试之间互相干扰。

### 11.5 需要「角色 / 权限」时

当前所有登录用户权限相同。要按角色限制，按以下顺序改：

1. 用户表加 `role` 列（新增迁移脚本，版本号取当前的下一个，如 `V4__add_role_to_sys_user.sql`，并同步 `SysUser` 与 `SysUserMapper.xml`）；
2. `JwtTokenService.issue(...)` 多写一个 `roles` 声明；
3. 注册权限转换器：

```java
@Bean
public JwtAuthenticationConverter jwtAuthenticationConverter() {
    JwtGrantedAuthoritiesConverter authorities = new JwtGrantedAuthoritiesConverter();
    authorities.setAuthoritiesClaimName("roles");
    authorities.setAuthorityPrefix("ROLE_");
    JwtAuthenticationConverter converter = new JwtAuthenticationConverter();
    converter.setJwtGrantedAuthoritiesConverter(authorities);
    return converter;
}
```

4. 在 `SecurityConfig` 里挂上：`oauth2ResourceServer(rs -> rs.jwt(jwt -> jwt.jwtAuthenticationConverter(jwtAuthenticationConverter())))`，然后按需声明：

```java
.requestMatchers(HttpMethod.DELETE, "/notes/**").hasRole("ADMIN")
```

> 注意：角色是写进令牌的，改角色后旧令牌在过期前仍是旧权限，必要时缩短 `ttl`。

### 11.6 自查清单

| 检查项                  | 说明                                           |
| ----------------------- | ---------------------------------------------- |
| 接口是否真的需要公开    | 默认受保护，只有明确要求才加白名单             |
| 身份是否只来自令牌      | 不接受客户端传入的 `userId` 作为身份           |
| 出参是否泄露敏感字段    | DTO 里不要出现 `password`                      |
| 是否有新的迁移脚本      | 改表一律新增 `V3__*.sql`，不修改已执行过的脚本 |
| 是否覆盖 401 / 200 用例 | 见 11.4                                        |
| 是否同步文档            | 更新 `README.md` 的接口表，必要时补充本文件    |
