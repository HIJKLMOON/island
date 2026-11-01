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
