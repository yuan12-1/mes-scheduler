-- 方案一：报工时快照工价与金额，改价只影响之后的报工，不改历史订单工资
ALTER TABLE t_work_report
  ADD COLUMN unit_price DECIMAL(8,2) NULL AFTER exception_note,
  ADD COLUMN amount DECIMAL(12,2) NULL AFTER unit_price;

-- 历史报工按当前工价回填（与改造前口径一致）
UPDATE t_work_report r
JOIN t_dispatch d ON d.id = r.dispatch_id
JOIN t_process p ON p.id = d.process_id
LEFT JOIN t_piece_rate pr ON pr.process_code = p.process_code
SET r.unit_price = IFNULL(pr.unit_price, 0),
    r.amount = ROUND(r.good_qty * IFNULL(pr.unit_price, 0), 2)
WHERE r.unit_price IS NULL;

ALTER TABLE t_work_report
  MODIFY unit_price DECIMAL(8,2) NOT NULL DEFAULT 0,
  MODIFY amount DECIMAL(12,2) NOT NULL DEFAULT 0;
