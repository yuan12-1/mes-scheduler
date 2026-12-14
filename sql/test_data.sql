-- ============================================================
-- 测试数据：3 张工单 × 5 道工序 + 6 台设备 + 2 个班次 + 人员 + 齐套
-- 对应实验二 T01：可排 3 张、挂起 0 张
-- ============================================================
USE tencent_mes;
SET NAMES utf8mb4;

DELETE FROM t_sched_task_param;
DELETE FROM t_sched_task;
DELETE FROM t_sched_result_item;
DELETE FROM t_sched_result;
DELETE FROM t_material_readiness;
DELETE FROM t_process;
DELETE FROM t_work_order;
DELETE FROM t_equipment;
DELETE FROM t_shift;
DELETE FROM t_employee_skill;

-- 一、工单（优先级 1 急单 / 2 高 / 3 普通）
INSERT INTO t_work_order
(id, work_order_no, customer_code, style_code, color_code, fabric_code, qty,
 priority_level, due_date, std_total_hours, order_status, lock_flag)
VALUES
(1, 'WO-2026-1121', 'C001', 'BAG-001', 'BLK', 'PU-01', 300, 1, '2026-11-25 18:00:00', 12.00, 1, 0),
(2, 'WO-2026-1122', 'C002', 'BAG-002', 'BRN', 'PU-02', 200, 2, '2026-11-26 18:00:00', 12.00, 1, 0),
(3, 'WO-2026-1123', 'C003', 'BAG-001', 'BLK', 'PU-01', 150, 3, '2026-11-27 18:00:00', 12.00, 1, 0);

-- 二、工序（每张 5 道，工序链刚性）
INSERT INTO t_process
(work_order_id, seq_no, process_code, process_name, std_hours,
 equip_type, equip_spec, workshop_code, skill_required, transfer_minutes, pre_process_id)
VALUES
(1, 1, 'P01', '下料',   1.00, '裁断机', '标准', 'CUT', NULL,      0, NULL),
(1, 2, 'P02', '裁断',   1.50, '裁断机', '标准', 'CUT', NULL,      0, 1),
(1, 3, 'P03', '车缝',   6.00, '高车',   '标准', 'SEW', 'SEW-ADV', 15, 2),
(1, 4, 'P04', '组装',   2.50, '组装线', '标准', 'ASM', NULL,      10, 3),
(1, 5, 'P05', '包装',   1.00, '包装台', '标准', 'PAK', NULL,       5, 4),
(2, 1, 'P01', '下料',   1.00, '裁断机', '标准', 'CUT', NULL,      0, NULL),
(2, 2, 'P02', '裁断',   1.50, '裁断机', '标准', 'CUT', NULL,      0, 6),
(2, 3, 'P03', '车缝',   6.00, '高车',   '标准', 'SEW', 'SEW-ADV', 15, 7),
(2, 4, 'P04', '组装',   2.50, '组装线', '标准', 'ASM', NULL,      10, 8),
(2, 5, 'P05', '包装',   1.00, '包装台', '标准', 'PAK', NULL,       5, 9),
(3, 1, 'P01', '下料',   1.00, '裁断机', '标准', 'CUT', NULL,      0, NULL),
(3, 2, 'P02', '裁断',   1.50, '裁断机', '标准', 'CUT', NULL,      0, 11),
(3, 3, 'P03', '车缝',   6.00, '高车',   '标准', 'SEW', 'SEW-ADV', 15, 12),
(3, 4, 'P04', '组装',   2.50, '组装线', '标准', 'ASM', NULL,      10, 13),
(3, 5, 'P05', '包装',   1.00, '包装台', '标准', 'PAK', NULL,       5, 14);

-- 三、设备（6 台，SEW-03 为瓶颈，丝印宽幅）
INSERT INTO t_equipment
(id, equip_code, equip_type, equip_spec, workshop_code, capacity_per_hour, setup_minutes, is_bottleneck, status)
VALUES
(1, 'CUT-01', '裁断机', '标准', 'CUT',  60, 30, 0, 0),
(2, 'SEW-01', '高车',   '标准', 'SEW',  30, 45, 0, 0),
(3, 'SEW-02', '高车',   '标准', 'SEW',  30, 45, 0, 0),
(4, 'SEW-03', '高车',   '宽幅', 'SEW',  25, 60, 1, 0),
(5, 'ASM-01', '组装线', '标准', 'ASM',  80, 20, 0, 0),
(6, 'PAK-01', '包装台', '标准', 'PAK', 120, 10, 0, 0);

-- 四、班次（白班 + 晚班，晚班跨日）
INSERT INTO t_shift
(workshop_code, shift_code, shift_type, start_time, end_time, effective_hours, max_daily_hours, cross_day)
VALUES
('ALL', 'DAY',  1, '08:00:00', '17:00:00', 8.00, 10.00, 0),
('ALL', 'NIGHT', 2, '17:00:00', '01:00:00', 7.50, 10.00, 1);

-- 五、人员技能（关键工序需持证）
INSERT INTO t_employee_skill
(employee_no, employee_name, skill_code, skill_level, workshop_code, available_flag)
VALUES
('E001', '张伟', 'SEW-ADV', 4, 'SEW', 1),
('E002', '李娜', 'SEW-ADV', 3, 'SEW', 1),
('E003', '王强', 'PACK',    1, 'PAK', 1);

-- 六、齐套快照（3 张全部齐套，对应 T01 挂起 0）
INSERT INTO t_material_readiness
(work_order_id, check_time, ready_rate, key_item_ready, shortage_json)
VALUES
(1, '2026-11-25 08:00:00', 1.0000, 1, NULL),
(2, '2026-11-25 08:00:00', 0.9800, 1, NULL),
(3, '2026-11-25 08:00:00', 1.0000, 1, NULL);
