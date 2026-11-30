/*
 * island 应用构建脚本。
 *
 * Spring Boot 插件负责可执行 jar（bootJar）与本地运行（bootRun）；
 * 依赖版本由 spring-boot-dependencies BOM 统一管理。
 */

plugins {
    java
    alias(libs.plugins.spring.boot)
}

group = "com.anetar"
version = "1.0.0"

java {
    toolchain {
        languageVersion = JavaLanguageVersion.of(21)
    }
}

dependencies {
    // 复用 packages/common 里的 Friend
    implementation(project(":common"))

    // Spring Boot
    implementation(platform(libs.spring.boot.bom))
    implementation(libs.spring.boot.starter.webmvc)
    implementation(libs.spring.boot.starter.validation)
    implementation(libs.spring.boot.starter.flyway)

    // 认证：Spring Security + JWT（Nimbus，版本由 BOM 管理）
    implementation(libs.spring.boot.starter.security)
    implementation(libs.spring.boot.starter.oauth2.resource.server)

    // MyBatis
    implementation(libs.mybatis.spring.boot.starter)

    // 数据库驱动与 Flyway 数据库模块（版本由 BOM 管理）
    runtimeOnly(libs.h2)
    runtimeOnly(libs.mysqlConnectorJ)
    runtimeOnly(libs.flywayMysql)

    // 测试
    testImplementation(libs.spring.boot.starter.test)
    testImplementation(libs.spring.boot.webmvc.test)
    testRuntimeOnly(libs.junit.platform.launcher)
}

springBoot {
    mainClass.set("com.anetar.island.IslandApplication")
}
