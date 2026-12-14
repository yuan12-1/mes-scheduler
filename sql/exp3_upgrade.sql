-- 报工补工时、班次、异常标记
ALTER TABLE t_work_report
  ADD COLUMN work_hours DECIMAL(5,2) NULL AFTER scrap_qty,
  ADD COLUMN shift_code VARCHAR(16) NULL AFTER work_hours,
  ADD COLUMN exception_flag TINYINT NOT NULL DEFAULT 0 AFTER shift_code,
  ADD COLUMN exception_note VARCHAR(255) NULL AFTER exception_flag;

-- 历史数据回填：工时取工序标准工时按比例折算，班次按报工时刻落在白班/晚班
UPDATE t_work_report r
JOIN t_dispatch d ON d.id = r.dispatch_id
JOIN t_process p ON p.id = d.process_id
SET r.work_hours = ROUND(p.std_hours * (r.good_qty + r.defect_qty + r.scrap_qty) / NULLIF(d.qty,0), 2)
WHERE r.work_hours IS NULL;

UPDATE t_work_report SET shift_code = 'DAY'
WHERE shift_code IS NULL AND TIME(report_time) >= '08:00:00' AND TIME(report_time) < '17:00:00';
UPDATE t_work_report SET shift_code = 'NIGHT'
WHERE shift_code IS NULL;

-- 排产冲突说明表（被阻断的工序单独记录，不混进明细）
CREATE TABLE IF NOT EXISTS t_sched_conflict (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  result_id BIGINT NOT NULL,
  work_order_id BIGINT NOT NULL,
  process_id BIGINT NOT NULL,
  conflict_desc VARCHAR(255) NOT NULL,
  KEY idx_conflict_result (result_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- 操作审计
CREATE TABLE IF NOT EXISTS t_oper_log (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  oper_type VARCHAR(32) NOT NULL,
  detail VARCHAR(500) NOT NULL,
  operator VARCHAR(32) NULL,
  create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  KEY idx_oper_time (create_time)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
