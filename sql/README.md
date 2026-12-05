# SQL 脚本清单与实跑校验结论

校验方式：每个脚本都在一次性隔离库（`qnct_flycheck` / `qnct_docker` / `qnct_snapnew` 等）里真实执行，再与线上 `qnct` 库逐表比对行数；结论不是靠读文件推断的。校验日期 2026-12-05，临时库已全部 `DROP`。

## 谁是权威

`backend/src/main/resources/db/migration/V1__init_schema.sql ~ V26__national_discrepancy_disposition.sql`（25 个，V21 预留）是唯一权威。空库首次启动后端即可自建全部 69 张业务表 + `flyway_schema_history`，CI 的 `FlywayMigrationCheckTest` 也按空库全量迁移校验。

本目录只放 Flyway 之外的东西，按用途分四个子目录。

## ops/ —— 手工运维 Runbook

| 脚本 | 用途 | 执行方式 |
| --- | --- | --- |
| `update_emission_factor_yearly.sql` | 排放因子年度换版（旧版 EXPIRED + 新版 EFFECTIVE，事务内完成） | 先往暂存表 `tmp_emission_factor_publish` 填本期因子，再整文件执行；暂存表为空时脚本自行退出并提示，不会发布 |
| `cleanup_demo_data.sql` | 起干净盘：TRUNCATE 47 张业务表，保留账号/角色权限/字典/配置/标准库/平台因子 | **破坏性**，执行前必须先 `deploy/backup.ps1` 或 `mysqldump`；`sys_hash_chain` 清空后应用会自动重建创世块 |
| `seed_ceads_emission_data.sql` | 重载 CEADS 国家 + 31 省 + 分行业排放 | 与 `V5__ceads_emission_data.sql` 字节一致，自带 `CREATE TABLE IF NOT EXISTS + DELETE + INSERT`，可重复执行。正常初始化不需要跑，只在重新拉数后使用（由 `scripts/import_ceads.py` 覆盖生成） |

## snapshot/ —— 整库复原

| 快照 | 内容 | 状态 |
| --- | --- | --- |
| `qnct_full_20261205.sql` | 线上 `qnct` 全量（70 表 + `flyway_schema_history`，排除手工临时表 `sys_hash_chain_bak_20261202`） | **当前权威**。隔离库复原后与线上 70/70 张表行数一致、中文无乱码 |
| `qnct_demo_backup_20261202.sql` | 只读演示库 `qnct_demo`（63 表） | 供 `MYSQL_DB_DEMO` 镜像恢复；该库不含账号，属设计如此 |

复原到任意库名：

```bash
mysql -uroot -p -e "CREATE DATABASE qnct_restore DEFAULT CHARACTER SET utf8mb4"
mysql -uroot -p --default-character-set=utf8mb4 qnct_restore < sql/snapshot/qnct_full_20261205.sql
```

快照里含 `flyway_schema_history`，恢复到新库后把 `MYSQL_DB` 指过去即可直接跑后端，不会重复迁移。需要新快照时用：

```bash
mysqldump -uroot -p --default-character-set=utf8mb4 --single-transaction --routines --triggers \
  --set-gtid-purged=OFF --no-tablespaces --ignore-table=qnct.sys_hash_chain_bak_20261202 \
  qnct > sql/snapshot/qnct_full_<日期>.sql
```

## baseline/ —— 已停用的旧手工基线

`01-schema.sql` / `02-base-data.sql` / `03-demo-seed.sql` 是 Flyway 之前手工初始化用的三件套，数据内容等价于 V1~V3（60 张共有表里 59 张行数一致）。**保留仅为留档，不要再用**，原因（均实测）：

- `01-schema.sql` 是手工维护的混合版本：比 V1 多 4 张后续迁移才建的表（`nat_emission_year`、`nat_sector_emission`、`prov_emission_year`、`sys_audit_snapshot`），却缺 10 张线上真表（`cbam_certificate`、`cbam_verification_report`、`compliance_calendar`、`energy_benchmark`、`ent_evidence_chain`、`methodology_library`、`policy_document`、`ref_cn_product`、`sc_scope3_rule`、`sys_api_key`），还留着 V17 已删除的 4 张死表（`carbon_result_item`、`carbon_task`、`gov_summary_snapshot`、`ocr_task`）和 `qnct_schema_version`。
- 它已预置 `sys_file.sha256`（V24 才新增的列），按 Docker 顺序跑会在 V24 报 `ERROR 1064/1060 Duplicate column name 'sha256'`，Flyway 中断 → 后端容器起不来。
- 它只灌到 V2，`sys_user=0`、`sys_org=0`；而 Flyway `baseline-version: 3` 会认为 V3 已执行并跳过 → 演示账号永远进不了库，全新部署无法登录。

`deploy/docker-compose.yml` 已停止把这两个文件挂进 `docker-entrypoint-initdb.d`，改为空库交给 Flyway 全量迁移。

## legacy/ —— 一次性历史脚本，禁止再执行

| 脚本 | 为什么留档 |
| --- | --- |
| `patch_permission_tree.sql` | 已被 V25 取代；在完整迁移库上执行报 `ERROR 1062 Duplicate entry '1' for key 'sys_permission.PRIMARY'` |
| `patch_role_permission.sql` | 已被 V25 取代；报 `Duplicate entry '1-1' for key 'sys_role_permission.uk_role_perm'` |
| `patch_fill_empty_tables.sql` | 已被 V4 取代；报 `Duplicate entry 'WL-2026-1128-001' for key 'ent_logistics_trip.uk_trip_no'` |
| `full-snapshot.sql` | 过期整库快照（62 表），缺 11 张真表，权限 55/110、因子 19/38、活动数据 143/586 都停在早期版本 → 由 `snapshot/qnct_full_20261205.sql` 取代 |
| `hashchain_repair_20261202.sql` | 12-02 断链修复的 65 条 UPDATE，已与线上 `block_seq 401~465` 全部一致、当前链 0 断点 → 无需再跑 |

## 已知小问题（未自动处理）

- `V1` 创建的 `qnct_schema_version` 表 V17 没删，线上已无此表，属库与脚本的轻微漂移；如需对齐应新增 `V27__drop_schema_version.sql`，不要改动已执行的迁移（会破坏 checksum）。
- 线上 `sys_dict_item=117` / `sys_config=12`，而 Flyway 全量重放得到 123 / 13，说明线上有运行期删改，不是脚本缺失。
- `cbam_certificate`、`cbam_verification_report` 两张表在任何迁移里都没有种子数据，线上那 2/3 条是运行期产生的 → 全新库这两个页面会是空列表，需要演示数据时得补一条迁移。
