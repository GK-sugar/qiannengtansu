-- ============================================================================
-- Demo 专用：为演示审计日志补充字段级变更快照
-- 仅由 -demo 初始化器执行；生产环境禁止执行本文件。
-- INSERT IGNORE 保证重复启动幂等。
-- ============================================================================

INSERT IGNORE INTO `sys_audit_snapshot`
(`audit_log_id`,`resource_type`,`resource_key`,`operation`,`before_json`,`after_json`,`changed_fields`,`trace_id`,`create_time`) VALUES
(7287,'GOV_INSPECTION_TASK','6507','UPDATE',
 '{"id":6507,"task_no":"HC-2026-0007","status":"PENDING","executor_id":null}',
 '{"id":6507,"task_no":"HC-2026-0007","status":"DOING","executor_id":5}',
 'status,executor_id',NULL,'2026-11-01 20:54:00'),
(7288,'GOV_CHECKIN_RECORD','6601','CREATE',NULL,
 '{"id":6601,"task_id":6501,"user_id":5,"status":"VALID","distance_m":100.0}',
 'id,task_id,user_id,status,distance_m',NULL,'2026-11-01 21:03:00'),
(7289,'LAB_REPORT','4001','UPDATE',
 '{"id":4001,"report_no":"LAB-2026-1001","parse_status":"PENDING","ocr_confidence":0.0}',
 '{"id":4001,"report_no":"LAB-2026-1001","parse_status":"CONFIRMED","ocr_confidence":0.9721}',
 'parse_status,ocr_confidence',NULL,'2026-11-01 21:12:00'),
(7290,'CARBON_PASSPORT','QN-PP-2026-0001','UPDATE',
 '{"passport_no":"QN-PP-2026-0001","status":"PENDING_NATIONAL","verify_token":null}',
 '{"passport_no":"QN-PP-2026-0001","status":"VALID","verify_token":"QNVT000001X7"}',
 'status,verify_token',NULL,'2026-11-01 21:21:00'),
(7293,'DATA_PACKAGE','5401','UPDATE',
 '{"id":5401,"package_no":"DB-2026-0001","status":"SUBMITTED"}',
 '{"id":5401,"package_no":"DB-2026-0001","status":"PASSED"}',
 'status',NULL,'2026-11-01 21:48:00'),
(7294,'PASSPORT_APPLICATION','SQ-2026-0001','UPDATE',
 '{"application_no":"SQ-2026-0001","status":"PENDING_NATIONAL","issued_time":null}',
 '{"application_no":"SQ-2026-0001","status":"ISSUED","issued_time":"2026-11-25 16:00:00"}',
 'status,issued_time',NULL,'2026-11-01 21:57:00'),
(7295,'SYS_USER_ROLE','5','UPDATE',
 '{"user_id":5,"role_ids":[3]}',
 '{"user_id":5,"role_ids":[3,5]}',
 'role_ids',NULL,'2026-11-01 22:06:00'),
(7296,'GOV_INSPECTION_TASK','6508','UPDATE',
 '{"id":6508,"task_no":"HC-2026-0008","status":"PENDING","executor_id":null}',
 '{"id":6508,"task_no":"HC-2026-0008","status":"DOING","executor_id":18}',
 'status,executor_id',NULL,'2026-11-01 22:15:00'),
(7297,'GOV_CHECKIN_RECORD','6602','CREATE',NULL,
 '{"id":6602,"task_id":6502,"user_id":18,"status":"VALID","distance_m":122.0}',
 'id,task_id,user_id,status,distance_m',NULL,'2026-11-01 22:24:00'),
(7299,'CARBON_PASSPORT','QN-PP-2026-0002','UPDATE',
 '{"passport_no":"QN-PP-2026-0002","status":"PENDING_NATIONAL","verify_token":null}',
 '{"passport_no":"QN-PP-2026-0002","status":"VALID","verify_token":"QNVT000002X7"}',
 'status,verify_token',NULL,'2026-11-01 22:42:00');
