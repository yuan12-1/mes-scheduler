-- 登录认证：用户表（演示账号由应用启动时自动初始化 admin/planner/worker，密码 123456）
CREATE TABLE IF NOT EXISTS sys_user (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  username VARCHAR(32) NOT NULL UNIQUE,
  password_hash VARCHAR(100) NOT NULL,
  display_name VARCHAR(32) NOT NULL,
  role VARCHAR(16) NOT NULL,
  employee_no VARCHAR(32) NULL,
  status TINYINT NOT NULL DEFAULT 1
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
