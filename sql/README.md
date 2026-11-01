# sql

手工维护的 DDL、种子数据和排查用 SQL 放这里。

应用启动时的版本化迁移由 **Flyway** 负责，脚本位于 `src/main/resources/db/migration/V*__*.sql`。

约定：

- 已执行过的迁移脚本不要修改，新增表结构变更时新增 `V2__xxx.sql`。
- `sql/` 目录只放参考 SQL / 手工脚本，不参与自动迁移。
