-- ============================================================
-- 箱包 MES · 智能排产模块 建表脚本
-- 数据库：tencent_mes    字符集：utf8mb4    引擎：InnoDB
-- 对应实验二：10 张表（主数据 6 + 任务 2 + 结果 2）
-- 执行顺序：主数据在前，任务与结果在后，结果明细依赖结果主表
-- ============================================================

CREATE DATABASE IF NOT EXISTS tencent_mes
  DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci;
USE tencent_mes;
SET NAMES utf8mb4;

-- ------------------------------------------------------------
-- 一、主数据组（6 张）
-- ------------------------------------------------------------
CREATE TABLE t_work_order (
  id              BIGINT        NOT NULL AUTO_INCREMENT,
  work_order_no   VARCHAR(32)   NOT NULL COMMENT '工单号',
  customer_code   VARCHAR(32)   NOT NULL COMMENT '客户编码',
  style_code      VARCHAR(32)   NOT NULL COMMENT '款号',
  color_code      VARCHAR(16)   NOT NULL COMMENT '颜色',
  fabric_code     VARCHAR(32)   NOT NULL COMMENT '面料',
  qty             INT           NOT NULL COMMENT '数量',
  priority_level  TINYINT       NOT NULL DEFAULT 3 COMMENT '1急2高3普通',
  due_date        DATETIME      NOT NULL COMMENT '合同交期',
  std_total_hours DECIMAL(8,2)  NOT NULL COMMENT '标准总工时',
  order_status    TINYINT       NOT NULL DEFAULT 1 COMMENT '1已下达2生产中3完工',
  lock_flag       TINYINT       NOT NULL DEFAULT 0 COMMENT '1已开工锁定',
  PRIMARY KEY (id),
  UNIQUE KEY uk_wo_no (work_order_no),
  KEY idx_pool (order_status, priority_level, due_date)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='工单表';

CREATE TABLE t_process (
  id               BIGINT       NOT NULL AUTO_INCREMENT,
  work_order_id    BIGINT       NOT NULL COMMENT '工单ID',
  seq_no           INT          NOT NULL COMMENT '工序顺序号',
  process_code     VARCHAR(32)  NOT NULL COMMENT '工序编码',
  process_name     VARCHAR(32)  NOT NULL COMMENT '工序名称',
  std_hours        DECIMAL(6,2) NOT NULL COMMENT '标准工时',
  equip_type       VARCHAR(16)  NOT NULL COMMENT '设备类型',
  equip_spec       VARCHAR(32)  DEFAULT NULL COMMENT '设备规格要求',
  workshop_code    VARCHAR(16)  NOT NULL COMMENT '所属车间',
  skill_required   VARCHAR(32)  DEFAULT NULL COMMENT '所需技能',
  transfer_minutes INT          NOT NULL DEFAULT 0 COMMENT '跨车间搬运分钟',
  pre_process_id   BIGINT       DEFAULT NULL COMMENT '前道工序ID',
  PRIMARY KEY (id),
  UNIQUE KEY uk_wo_seq (work_order_id, seq_no),
  KEY idx_equip_type (equip_type, equip_spec)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='工序表';

CREATE TABLE t_equipment (
  id                BIGINT      NOT NULL AUTO_INCREMENT,
  equip_code        VARCHAR(32) NOT NULL COMMENT '设备编号',
  equip_type        VARCHAR(16) NOT NULL COMMENT '设备类型',
  equip_spec        VARCHAR(32) DEFAULT NULL COMMENT '设备规格',
  workshop_code     VARCHAR(16) NOT NULL COMMENT '所属车间',
  capacity_per_hour INT         NOT NULL DEFAULT 1 COMMENT '小时产能',
  setup_minutes     INT         NOT NULL DEFAULT 30 COMMENT '换型分钟',
  is_bottleneck     TINYINT     NOT NULL DEFAULT 0 COMMENT '1瓶颈',
  status            TINYINT     NOT NULL DEFAULT 0 COMMENT '0可用1维护2停用',
  PRIMARY KEY (id),
  UNIQUE KEY uk_equip_code (equip_code),
  KEY idx_candidate (equip_type, equip_spec, status)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='设备表';

CREATE TABLE t_shift (
  id               BIGINT       NOT NULL AUTO_INCREMENT,
  workshop_code    VARCHAR(16)  NOT NULL COMMENT '车间编码',
  shift_code       VARCHAR(16)  NOT NULL COMMENT '班次编码',
  shift_type       TINYINT      NOT NULL DEFAULT 1 COMMENT '1正常班2加班班次',
  start_time       TIME         NOT NULL COMMENT '班次开始',
  end_time         TIME         NOT NULL COMMENT '班次结束',
  effective_hours  DECIMAL(4,2) NOT NULL COMMENT '有效工时',
  max_daily_hours  DECIMAL(4,2) NOT NULL DEFAULT 10.00 COMMENT '单班工时上限',
  cross_day        TINYINT      NOT NULL DEFAULT 0 COMMENT '1跨日班次',
  PRIMARY KEY (id),
  UNIQUE KEY uk_shift (workshop_code, shift_code),
  KEY idx_workshop (workshop_code)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='班次表';

CREATE TABLE t_employee_skill (
  id             BIGINT      NOT NULL AUTO_INCREMENT,
  employee_no    VARCHAR(32) NOT NULL COMMENT '工号',
  employee_name  VARCHAR(32) NOT NULL COMMENT '姓名',
  skill_code     VARCHAR(32) NOT NULL COMMENT '技能编码',
  skill_level    TINYINT     NOT NULL DEFAULT 2 COMMENT '1初级2中级3高级4持证',
  workshop_code  VARCHAR(16) NOT NULL COMMENT '所属车间',
  available_flag TINYINT     NOT NULL DEFAULT 1 COMMENT '1在岗0离岗',
  PRIMARY KEY (id),
  UNIQUE KEY uk_emp_skill (employee_no, skill_code),
  KEY idx_skill (skill_code, skill_level, available_flag)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='人员技能表';

CREATE TABLE t_material_readiness (
  id             BIGINT       NOT NULL AUTO_INCREMENT,
  work_order_id  BIGINT       NOT NULL COMMENT '工单ID',
  check_time     DATETIME     NOT NULL COMMENT '齐套检查时间',
  ready_rate     DECIMAL(5,4) NOT NULL DEFAULT 0 COMMENT '齐套率0~1',
  key_item_ready TINYINT      NOT NULL DEFAULT 0 COMMENT '1关键件齐套',
  shortage_json  JSON         DEFAULT NULL COMMENT '缺料清单',
  PRIMARY KEY (id),
  KEY idx_wo_time (work_order_id, check_time)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='齐套快照表';
-- ------------------------------------------------------------
-- 二、任务组（2 张）
-- ------------------------------------------------------------
CREATE TABLE t_sched_task (
  id             BIGINT      NOT NULL AUTO_INCREMENT,
  task_no        VARCHAR(32) NOT NULL COMMENT '任务号',
  strategy_type  VARCHAR(24) NOT NULL COMMENT 'RULE_HEURISTIC',
  scope_json     JSON        NOT NULL COMMENT '工单范围',
  lock_base_time DATETIME    DEFAULT NULL COMMENT '冻结边界',
  status         TINYINT     NOT NULL DEFAULT 0 COMMENT '0待执行1执行中2完成3失败',
  version        INT         NOT NULL DEFAULT 1 COMMENT '重排版本',
  create_by      VARCHAR(32) NOT NULL COMMENT '操作人',
  create_time    DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (id),
  UNIQUE KEY uk_task_no (task_no),
  KEY idx_status (status, create_time)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='排产任务表';

CREATE TABLE t_sched_task_param (
  id          BIGINT      NOT NULL AUTO_INCREMENT,
  task_id     BIGINT      NOT NULL COMMENT '任务ID',
  param_key   VARCHAR(32) NOT NULL COMMENT '参数键',
  param_value VARCHAR(64) DEFAULT NULL COMMENT '参数值',
  param_json  JSON        DEFAULT NULL COMMENT '结构化参数',
  PRIMARY KEY (id),
  UNIQUE KEY uk_task_key (task_id, param_key),
  KEY idx_task (task_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='排产策略参数表';
-- ------------------------------------------------------------
-- 三、结果组（2 张）
-- ------------------------------------------------------------
CREATE TABLE t_sched_result (
  id              BIGINT       NOT NULL AUTO_INCREMENT,
  task_id         BIGINT       NOT NULL COMMENT '任务ID',
  makespan_hours  DECIMAL(8,2) NOT NULL COMMENT '总工期(小时)',
  avg_utilization DECIMAL(5,4) NOT NULL DEFAULT 0 COMMENT '平均设备利用率',
  on_time_count   INT          NOT NULL DEFAULT 0 COMMENT '按期工单数',
  delayed_count   INT          NOT NULL DEFAULT 0 COMMENT '延期工单数',
  setup_count     INT          NOT NULL DEFAULT 0 COMMENT '换线次数',
  conflict_count  INT          NOT NULL DEFAULT 0 COMMENT '冲突条数',
  param_snapshot  JSON         NOT NULL COMMENT '参数快照',
  publish_status  TINYINT      NOT NULL DEFAULT 0 COMMENT '0草稿1已发布2失效',
  create_time     DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (id),
  UNIQUE KEY uk_task (task_id),
  KEY idx_publish (publish_status, create_time)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='排产结果主表';

CREATE TABLE t_sched_result_item (
  id            BIGINT       NOT NULL AUTO_INCREMENT,
  result_id     BIGINT       NOT NULL COMMENT '结果主表ID',
  work_order_id BIGINT       NOT NULL COMMENT '工单ID',
  process_id    BIGINT       NOT NULL COMMENT '工序ID',
  equip_id      BIGINT       NOT NULL COMMENT '设备ID',
  employee_no   VARCHAR(32)  DEFAULT NULL COMMENT '操作工号',
  plan_start    DATETIME     NOT NULL COMMENT '计划开始',
  plan_end      DATETIME     NOT NULL COMMENT '计划结束',
  sort_key      VARCHAR(64)  NOT NULL COMMENT 'P1|2026-11-25|CR0.87',
  rule_applied  VARCHAR(32)  DEFAULT NULL COMMENT '命中规则',
  conflict_desc VARCHAR(255) DEFAULT NULL COMMENT '冲突与降级原因',
  PRIMARY KEY (id),
  KEY idx_result (result_id, plan_start),
  KEY idx_equip_time (equip_id, plan_start, plan_end)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='排产结果明细表';

-- 完
