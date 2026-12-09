-- ============================================================================
-- 排放因子年度换版 Runbook（可执行，手工执行；不要放进 Flyway）
-- ============================================================================
-- 目标：同一 factor_code 在任意时刻只能有一条 EFFECTIVE。
--       发布新版时：旧版置 EXPIRED 并回填 valid_to = 发布日 - 1 天；
--       新版以 EFFECTIVE 插入，valid_from = 发布日、valid_to = NULL。
--
-- 保障：
--   1) 事务内完成“旧版失效 + 新版生效”，任一步失败整体回滚；
--   2) 同一 factor_code 在暂存表内重复、或 (factor_code, version)
--      已存在（含历史 EXPIRED 行）时，直接报错，不产生半发布状态；
--   3) 已存在 valid_from >= 发布日的 EFFECTIVE 版本时拒绝重复发布；
--   4) 发布后再次校验：全库同一 factor_code 的 EFFECTIVE 必须恰好 1 条；
--   5) 发布前后对 carbon_report / ent_activity_data 做行数与数值指纹，
--      不一致立即回滚，历史核算结果不重算。
--
-- 执行方式（在项目根目录，使用 mysql 客户端）：
--   mysql -h 127.0.0.1 -P 3306 -u <user> -p --default-character-set=utf8mb4 \
--         qnct < sql/update_emission_factor_yearly.sql
--
-- 注意：
--   * 本脚本只改 emission_factor 的状态/有效期，不 UPDATE 任何核算结果表；
--     历史任务仍引用发布时确定的版本快照，不会因换版被重算。
--   * 请先在预发库演练；生产执行前做一次备份（deploy/backup.ps1）。
--   * 同一 factor_code 下 version 必须唯一（emission_factor 唯一键为 factor_code + version）。
-- ============================================================================

-- ----------------------------------------------------------------------------
-- 0. 本期参数（执行前只改这里）
-- ----------------------------------------------------------------------------
SET @publish_date = '2027-01-01';   -- 新版生效日（旧版 valid_to = 该日 - 1 天）
SET @operator_id   = 1;             -- 审核人 sys_user.id，用于 audit_by

-- ----------------------------------------------------------------------------
-- 1. 暂存本期新版因子
--    每个 factor_code 只允许一行；字段含义与原表一致。
--    下面两条是示例，默认注释。执行前取消注释并替换为当期公告值：
--      - 全国电网平均排放因子：生态环境部年度公告
--      - 贵州省级电网因子：贵州省生态环境厅年度数据
--    燃料/F-gas 等同理，按需追加。
-- ----------------------------------------------------------------------------
DROP TABLE IF EXISTS `tmp_emission_factor_publish`;
CREATE TABLE `tmp_emission_factor_publish` (
  `factor_code`  VARCHAR(64)  NOT NULL COMMENT '因子编码',
  `factor_name`  VARCHAR(128) NOT NULL COMMENT '因子名称',
  `category`     VARCHAR(32)  NOT NULL COMMENT '类别: ENERGY/MATERIAL/TRANSPORT/PROCESS/WASTE',
  `factor_value` DECIMAL(18,6) NOT NULL COMMENT '排放因子数值',
  `unit`         VARCHAR(32)  NOT NULL COMMENT '单位',
  `scope`        VARCHAR(8)   DEFAULT NULL COMMENT '排放范围 1/2/3',
  `factor_year`  INT          DEFAULT NULL COMMENT '因子发布年度',
  `geo_scope`    VARCHAR(32)  DEFAULT NULL COMMENT 'NATIONAL/PROVINCE_GZ/REGIONAL/CBAM_DEFAULT',
  `version`      VARCHAR(32)  NOT NULL COMMENT '版本号，须全局唯一，如 V2027',
  `source_org`   VARCHAR(64)  DEFAULT NULL COMMENT '来源机构/标准',
  `owner_org_id` BIGINT UNSIGNED DEFAULT NULL COMMENT '归属机构；平台/省级统一发布填 NULL',
  `data_scope`   VARCHAR(16)  NOT NULL DEFAULT 'PLATFORM' COMMENT 'PLATFORM/GOV/ENTERPRISE',
  KEY `idx_tmp_factor_code` (`factor_code`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci
  COMMENT='年度换版暂存表（执行后删除）';

-- 示例 A：全国电网平均排放因子
-- INSERT INTO `tmp_emission_factor_publish`
--   (`factor_code`,`factor_name`,`category`,`factor_value`,`unit`,`scope`,`factor_year`,
--    `geo_scope`,`version`,`source_org`,`owner_org_id`,`data_scope`)
-- VALUES
--   ('EF-ELEC-NATIONAL','全国电网平均排放因子','ENERGY',0.536600,'kgCO2e/kWh','2',2027,
--    'NATIONAL','V2027','生态环境部',NULL,'PLATFORM');

-- 示例 B：贵州省电网平均排放因子
-- INSERT INTO `tmp_emission_factor_publish`
--   (`factor_code`,`factor_name`,`category`,`factor_value`,`unit`,`scope`,`factor_year`,
--    `geo_scope`,`version`,`source_org`,`owner_org_id`,`data_scope`)
-- VALUES
--   ('EF-ELEC-GZ','贵州省电网平均排放因子','ENERGY',0.498900,'kgCO2e/kWh','2',2027,
--    'PROVINCE_GZ','V2027','生态环境部、国家统计局公告2024年第33号',NULL,'PLATFORM');

-- ----------------------------------------------------------------------------
-- 2. 历史核算指纹（发布前后必须一致）
--    carbon_report.total_co2e 是已出账报告，ent_activity_data 是活动数据底账；
--    换版只影响后续新填报，不允许改动这些历史数值。
--    注意：carbon_task / carbon_result_item 已在 V17 删除，不能用它们做指纹。
-- ----------------------------------------------------------------------------
DROP TABLE IF EXISTS `tmp_emission_factor_accounting_guard`;
CREATE TABLE `tmp_emission_factor_accounting_guard` AS
SELECT
  (SELECT COUNT(*) FROM `carbon_report`)                              AS `report_cnt`,
  (SELECT COALESCE(SUM(`total_co2e`),0) FROM `carbon_report`)         AS `report_total`,
  (SELECT COUNT(*) FROM `ent_activity_data`)                          AS `activity_cnt`,
  (SELECT COALESCE(SUM(`quantity`),0) FROM `ent_activity_data`)       AS `activity_qty`,
  (SELECT COALESCE(SUM(`emission_co2e`),0) FROM `ent_activity_data`)  AS `activity_emission`;

-- ----------------------------------------------------------------------------
-- 3. 发布过程（幂等：每个会话先 DROP 再 CREATE）
-- ----------------------------------------------------------------------------
DROP PROCEDURE IF EXISTS `sp_publish_emission_factor_versions`;

DELIMITER $$

CREATE PROCEDURE `sp_publish_emission_factor_versions`(
  IN `p_publish_date` DATE,
  IN `p_operator_id`  BIGINT UNSIGNED
)
COMMENT '排放因子年度换版：旧版 EXPIRED + 回填 valid_to + 新版 EFFECTIVE（事务）'
BEGIN
  DECLARE `v_lock`          INT DEFAULT 0;
  DECLARE `v_cnt`           INT DEFAULT 0;
  DECLARE `v_published`     INT DEFAULT 0;
  DECLARE `v_has_guard`     INT DEFAULT 0;
  DECLARE `v_msg`           VARCHAR(255) DEFAULT '';
  DECLARE `v_conflict`      VARCHAR(255) DEFAULT NULL;
  DECLARE `v_dup_code`      VARCHAR(64)  DEFAULT NULL;
  DECLARE `v_g_report_cnt`       BIGINT DEFAULT 0;
  DECLARE `v_g_report_total`     DECIMAL(30,6) DEFAULT 0;
  DECLARE `v_g_activity_cnt`     BIGINT DEFAULT 0;
  DECLARE `v_g_activity_qty`     DECIMAL(30,6) DEFAULT 0;
  DECLARE `v_g_activity_emission` DECIMAL(30,6) DEFAULT 0;
  DECLARE `v_report_cnt`         BIGINT DEFAULT 0;
  DECLARE `v_report_total`       DECIMAL(30,6) DEFAULT 0;
  DECLARE `v_activity_cnt`       BIGINT DEFAULT 0;
  DECLARE `v_activity_qty`       DECIMAL(30,6) DEFAULT 0;
  DECLARE `v_activity_emission`  DECIMAL(30,6) DEFAULT 0;

  DECLARE EXIT HANDLER FOR SQLEXCEPTION
  BEGIN
    ROLLBACK;
    DO RELEASE_LOCK('qnct.emission_factor.yearly');
    RESIGNAL;
  END;

  IF `p_publish_date` IS NULL THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'publish_date 不能为空';
  END IF;
  IF `p_operator_id` IS NULL THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'operator_id 不能为空';
  END IF;

  -- 同一时间只允许一个发布会话，避免并发换版产生双 EFFECTIVE
  SELECT GET_LOCK('qnct.emission_factor.yearly', 10) INTO `v_lock`;
  IF `v_lock` <> 1 THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '另一个因子发布会话正在执行，请稍后重试';
  END IF;

  SELECT COUNT(*) INTO `v_cnt` FROM `tmp_emission_factor_publish`;
  SET `v_published` = `v_cnt`;
  IF `v_cnt` = 0 THEN
    SELECT '暂存表为空：未发布任何因子（请先在 tmp_emission_factor_publish 中填写本期因子）' AS `result`;
    DO RELEASE_LOCK('qnct.emission_factor.yearly');
  ELSE
    -- 3.1 暂存表内同一 factor_code 不能出现两次
    SELECT `factor_code` INTO `v_dup_code`
      FROM `tmp_emission_factor_publish`
     GROUP BY `factor_code`
    HAVING COUNT(*) > 1
     LIMIT 1;
    IF `v_dup_code` IS NOT NULL THEN
      SET `v_msg` = CONCAT('暂存表中 factor_code 重复：', `v_dup_code`);
      SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = `v_msg`;
    END IF;

    -- 3.2 重复发布冲突：同一 (factor_code, version) 已存在（含历史行）
    SELECT CONCAT(`t`.`factor_code`, ' / ', `t`.`version`,
                  ' 已存在（status=', `f`.`status`, '）') INTO `v_conflict`
      FROM `tmp_emission_factor_publish` `t`
      JOIN `emission_factor` `f`
        ON `f`.`factor_code` = `t`.`factor_code`
       AND `f`.`version` = `t`.`version`
     LIMIT 1;
    IF `v_conflict` IS NOT NULL THEN
      SET `v_msg` = CONCAT('重复发布冲突：', `v_conflict`, '；请更换 version 或先核对历史数据');
      SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = `v_msg`;
    END IF;

    -- 3.3 已存在同发布日或更晚生效的 EFFECTIVE 版本：拒绝同日重复发布
    SELECT CONCAT(`factor_code`, ' 当前 EFFECTIVE 版本 ', `version`,
                  ' 的 valid_from=', `valid_from`) INTO `v_conflict`
      FROM `emission_factor`
     WHERE `status` = 'EFFECTIVE'
       AND `factor_code` IN (SELECT `factor_code` FROM `tmp_emission_factor_publish`)
       AND `valid_from` IS NOT NULL
       AND `valid_from` >= `p_publish_date`
     LIMIT 1;
    IF `v_conflict` IS NOT NULL THEN
      SET `v_msg` = CONCAT('重复发布冲突：', `v_conflict`, '；请确认发布日或先下线该版本');
      SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = `v_msg`;
    END IF;

    START TRANSACTION;

    -- 3.4 旧版 EXPIRED，并回填 valid_to = 发布日 - 1 天
    UPDATE `emission_factor` `f`
      JOIN `tmp_emission_factor_publish` `t`
        ON `t`.`factor_code` = `f`.`factor_code`
       SET `f`.`status`     = 'EXPIRED',
           `f`.`valid_to`   = DATE_SUB(`p_publish_date`, INTERVAL 1 DAY),
           `f`.`update_time` = NOW()
     WHERE `f`.`status` = 'EFFECTIVE';

    -- 3.5 新版 EFFECTIVE（valid_to 必须为空，保证新版本长期有效）
    INSERT INTO `emission_factor`
      (`factor_code`,`factor_name`,`category`,`factor_value`,`unit`,`scope`,
       `factor_year`,`geo_scope`,`version`,`source_org`,`owner_org_id`,`data_scope`,
       `valid_from`,`valid_to`,`status`,`audit_by`,`audit_time`,
       `create_time`,`update_time`,`deleted`)
    SELECT
       `t`.`factor_code`,`t`.`factor_name`,`t`.`category`,`t`.`factor_value`,`t`.`unit`,`t`.`scope`,
       `t`.`factor_year`,`t`.`geo_scope`,`t`.`version`,`t`.`source_org`,`t`.`owner_org_id`,`t`.`data_scope`,
       `p_publish_date`, NULL, 'EFFECTIVE', `p_operator_id`, NOW(),
       NOW(), NOW(), 0
      FROM `tmp_emission_factor_publish` `t`;

    -- 3.6 全库校验：同一 factor_code 的 EFFECTIVE 必须恰好 1 条
    SELECT COUNT(*) INTO `v_cnt`
      FROM (
        SELECT `factor_code`
          FROM `emission_factor`
         WHERE `status` = 'EFFECTIVE'
         GROUP BY `factor_code`
        HAVING COUNT(*) <> 1
      ) `dup`;
    IF `v_cnt` > 0 THEN
      SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '换版后存在 factor_code 的 EFFECTIVE 数量不为 1，已回滚';
    END IF;

    -- 3.7 历史核算指纹校验（若 runbook 已创建 guard 表）
    SELECT COUNT(*) INTO `v_has_guard`
      FROM `information_schema`.`tables`
     WHERE `table_schema` = DATABASE()
       AND `table_name` = 'tmp_emission_factor_accounting_guard';
    IF `v_has_guard` = 1 THEN
      SELECT `report_cnt`, `report_total`, `activity_cnt`, `activity_qty`, `activity_emission`
        INTO `v_g_report_cnt`, `v_g_report_total`, `v_g_activity_cnt`, `v_g_activity_qty`, `v_g_activity_emission`
        FROM `tmp_emission_factor_accounting_guard` LIMIT 1;

      SELECT COUNT(*), COALESCE(SUM(`total_co2e`),0)
        INTO `v_report_cnt`, `v_report_total`
        FROM `carbon_report`;
      SELECT COUNT(*), COALESCE(SUM(`quantity`),0), COALESCE(SUM(`emission_co2e`),0)
        INTO `v_activity_cnt`, `v_activity_qty`, `v_activity_emission`
        FROM `ent_activity_data`;

      IF `v_report_cnt` <> `v_g_report_cnt`
         OR `v_report_total` <> `v_g_report_total`
         OR `v_activity_cnt` <> `v_g_activity_cnt`
         OR `v_activity_qty` <> `v_g_activity_qty`
         OR `v_activity_emission` <> `v_g_activity_emission` THEN
        SIGNAL SQLSTATE '45000'
          SET MESSAGE_TEXT = '历史核算数据发生变化，发布已回滚（请检查是否有并发重算）';
      END IF;
    END IF;

    COMMIT;
    DO RELEASE_LOCK('qnct.emission_factor.yearly');

    SELECT CONCAT('发布成功：', `v_published`, ' 个 factor_code 已换版') AS `result`;
  END IF;
END$$

DELIMITER ;

-- ----------------------------------------------------------------------------
-- 4. 执行换版
-- ----------------------------------------------------------------------------
CALL `sp_publish_emission_factor_versions`(@publish_date, @operator_id);

-- ----------------------------------------------------------------------------
-- 5. 执行后核验（任何一项异常都必须按回滚预案处理）
-- ----------------------------------------------------------------------------
-- 5.1 本期因子：旧版应 EXPIRED 且有 valid_to，新版应 EFFECTIVE 且 valid_to 为空
SELECT `factor_code`, `version`, `factor_value`, `valid_from`, `valid_to`, `status`
  FROM `emission_factor`
 WHERE `factor_code` IN (SELECT `factor_code` FROM `tmp_emission_factor_publish`)
 ORDER BY `factor_code`, `valid_from`, `version`;

-- 5.2 全库同一 factor_code 只应有一条 EFFECTIVE（应返回 0 行）
SELECT `factor_code`, COUNT(*) AS `effective_cnt`
  FROM `emission_factor`
 WHERE `status` = 'EFFECTIVE'
 GROUP BY `factor_code`
HAVING COUNT(*) > 1;

-- 5.3 新版有效区间不得倒挂（应返回 0 行）
SELECT `factor_code`, `version`, `valid_from`, `valid_to`
  FROM `emission_factor`
 WHERE `valid_to` IS NOT NULL AND `valid_from` IS NOT NULL AND `valid_to` < `valid_from`;

-- 5.4 历史核算指纹：应为 unchanged
SELECT
  CASE WHEN `report_cnt` = (SELECT COUNT(*) FROM `carbon_report`)
         AND `report_total` = (SELECT COALESCE(SUM(`total_co2e`),0) FROM `carbon_report`)
         AND `activity_cnt` = (SELECT COUNT(*) FROM `ent_activity_data`)
         AND `activity_qty` = (SELECT COALESCE(SUM(`quantity`),0) FROM `ent_activity_data`)
         AND `activity_emission` = (SELECT COALESCE(SUM(`emission_co2e`),0) FROM `ent_activity_data`)
       THEN 'unchanged' ELSE 'CHANGED' END AS `accounting_guard`
  FROM `tmp_emission_factor_accounting_guard`;

-- ----------------------------------------------------------------------------
-- 6. 清理本次会话的临时对象（保留 emission_factor 换版结果）
-- ----------------------------------------------------------------------------
DROP PROCEDURE IF EXISTS `sp_publish_emission_factor_versions`;
DROP TABLE IF EXISTS `tmp_emission_factor_publish`;
DROP TABLE IF EXISTS `tmp_emission_factor_accounting_guard`;

-- ============================================================================
-- 回滚预案（发布后才发现数据有误时，按发布前的备份恢复；不要在业务库手工
-- UPDATE 回滚状态，否则审计轨迹和 valid_to 会不一致）：
--   1) deploy/backup.ps1 生成发布前备份；
--   2) 发布异常时停止后端写入，deploy/restore.ps1 -File <发布前备份> 恢复；
--   3) 重启后端，Flyway 校验通过后再恢复流量。
-- ============================================================================
