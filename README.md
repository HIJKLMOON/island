# island

Spring Boot 4.1 + MyBatis + Flyway 示例应用，默认端口 8080。

## 技术栈

- Java 21 / Spring Boot 4.1.2
- Spring MVC（内嵌 Tomcat）
- Spring Security 7 + JWT（HS256，无状态认证）
- MyBatis 4.1.0
- Flyway 12（迁移脚本：`src/main/resources/db/migration`）
- 默认 H2 文件库（`./data/island`），可切换 MySQL

## 目录结构

```text
src/main/java/com/center/island/
├── IslandApplication.java
├── common/
│   ├── config/          # 全局 Bean 配置
│   ├── exception/       # 全局异常处理
│   ├── result/          # 统一响应体
│   ├── security/        # JWT 签发与校验、安全过滤链、401/403 响应
│   └── util/            # 通用工具
└── modules/
    ├── auth/            # 登录、注册、当前用户
    │   ├── controller/
    │   ├── service/
    │   │   └── impl/
    │   ├── mapper/
    │   ├── domain/
    │   └── dto/
    │       ├── request/
    │       └── response/
    └── hello/           # 示例业务模块
        ├── controller/
        ├── service/
        │   └── impl/
        ├── mapper/      # MyBatis Mapper
        ├── domain/      # 领域对象
        └── dto/
            ├── request/
            └── response/
```

新增业务域时，在 `modules/` 下建同名模块，复制 `hello` 的分层即可。

## 运行

```sh
./gradlew :island:bootRun
```

除 `/auth/login`、`/auth/register` 外，所有接口都需要在请求头带 `Authorization: Bearer <token>`。

先登录（内置演示账号 `admin` / `admin123`）：

```sh
curl -X POST http://localhost:8080/auth/login \
  -H 'Content-Type: application/json' \
  -d '{"username":"admin","password":"admin123"}'
```

响应：

```json
{
  "code": 0,
  "message": "ok",
  "data": {
    "accessToken": "eyJhbGciOiJIUzI1NiJ9...",
    "tokenType": "Bearer",
    "expiresIn": 3600,
    "user": { "id": 1, "username": "admin", "nickname": "管理员" }
  }
}
```

带上令牌访问业务接口：

```sh
curl http://localhost:8080/hello -H 'Authorization: Bearer <accessToken>'
```

```json
{"code":0,"message":"ok","data":{"message":"Hello World! island"}}
```

## 认证

| 接口 | 方法 | 是否需要令牌 | 说明 |
|---|---|---|---|
| `/auth/login` | POST | 否 | 用户名密码登录，返回 JWT |
| `/auth/register` | POST | 否 | 注册并直接返回 JWT |
| `/auth/me` | GET | 是 | 返回令牌中携带的当前用户 |

请求体：

```json
{"username":"admin","password":"admin123","nickname":"管理员"}
```

`/auth/login` 只需要 `username`、`password`；`/auth/register` 的 `username` 为 3-64 位字母/数字/下划线，`password` 为 6-64 位，`nickname` 可省略。

错误响应沿用统一结构，HTTP 状态码与 `code` 一致：

| 场景 | HTTP | message |
|---|---|---|
| 用户名或密码错误 | 401 | 用户名或密码错误 |
| 账号被禁用（`status = 0`） | 403 | 账号已被禁用 |
| 未携带令牌 | 401 | 未提供访问令牌 |
| 令牌无效或已过期 | 401 | 访问令牌无效或已过期 |
| 用户名已存在 | 400 | 用户名已存在 |
| 参数校验失败 | 400 | 具体字段提示 |

相关配置（`application.yml`）：

```yaml
island:
  security:
    jwt:
      secret: ${ISLAND_JWT_SECRET:island-dev-only-secret-change-me-in-production}
      issuer: island
      ttl: 1h
```

- `secret`：HS256 对称密钥，至少 32 字节，**生产环境必须通过环境变量 `ISLAND_JWT_SECRET` 覆盖默认值**；密钥不足 32 字节时启动失败。
- `ttl`：访问令牌有效期，默认 1 小时。
- 令牌载荷：`sub` 为用户名，`uid` 为用户 id，`nickname` 为昵称；服务端无状态，不保存会话。
- 修改账号密码或禁用账号后，已签发的令牌在过期前仍然有效；需要即时失效时需额外实现令牌黑名单或缩短 `ttl`。

## 测试

```sh
./gradlew :island:test
```

测试使用 H2 内存库，Flyway 会自动执行迁移。

## 构建可执行 jar

```sh
./gradlew :island:bootJar
cd apps/island
java -jar build/libs/island-1.0.0.jar
```

## 切换 MySQL

默认配置使用 H2 文件库，无需外部依赖。切换 MySQL 时：

1. 创建数据库 `island`。
2. 修改 `application.yml` 的 `spring.datasource`，或启动时覆盖：

```sh
./gradlew :island:bootRun --args='--spring.datasource.url=jdbc:mysql://localhost:3306/island?useUnicode=true&characterEncoding=utf8&serverTimezone=Asia/Shanghai --spring.datasource.username=root --spring.datasource.password=root --spring.datasource.driver-class-name=com.mysql.cj.jdbc.Driver'
```

`mysql-connector-j` 和 `flyway-mysql` 已在构建脚本中声明，版本由 Spring Boot BOM 管理。

## SQL

- Flyway 迁移：`src/main/resources/db/migration/`
- 手工 DDL / 参考 SQL：`sql/`
