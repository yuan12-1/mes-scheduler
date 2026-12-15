-- 将 worker 演示账号绑定为工人 E001（张伟）：只做身份与数据范围绑定，不增模块
ALTER TABLE sys_user ADD COLUMN employee_no VARCHAR(32) NULL AFTER role;
UPDATE sys_user SET employee_no='E001', display_name='张伟' WHERE username='worker';
