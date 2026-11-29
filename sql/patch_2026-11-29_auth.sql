-- 演示账号密码占位符 → 真实 BCrypt 哈希（口令保持各端演示口令）
-- superadmin/admin888 · gov*/gov888 · agency/agency888 · enterprise*/ent888 · national/nat888
UPDATE `sys_user` SET `password`='$2a$10$HrZ9Y5c4EFts9yHaUO7S6e6OLEk/IX62IkAFph/hGtYSYtZOWGqe.' WHERE `username`='superadmin';
UPDATE `sys_user` SET `password`='$2a$10$TmoA5jFNej.lmurPdpawDOvWrENB0ouvHox9sjWblrkNEzgYbbal.' WHERE `username`='national';
UPDATE `sys_user` SET `password`='$2a$10$za79rLBsO11sucFZd.kwS.IyRpbepf9cQcly.WZIRhNjdfrfdPBmq' WHERE `user_type`='GOV' AND `username`<>'national';
UPDATE `sys_user` SET `password`='$2a$10$yA2cuMy8L7jYzv2GUC2uSOQlElUiMdxGSDFeO4GboiR0ugJHCHGWm' WHERE `user_type`='AGENCY';
UPDATE `sys_user` SET `password`='$2a$10$hT.60lWFF1xaGBshpSiQFOSRkrrE7fF298hOD5EKB2zhpdsiBMOma' WHERE `user_type`='ENTERPRISE';
