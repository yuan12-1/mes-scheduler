package com.mes.scheduler.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.mes.scheduler.common.BizException;
import com.mes.scheduler.dto.CheckCreateDTO;
import com.mes.scheduler.dto.InboundCreateDTO;
import com.mes.scheduler.dto.ReportCreateDTO;
import com.mes.scheduler.entity.Dispatch;
import com.mes.scheduler.entity.InventoryIn;
import com.mes.scheduler.entity.MesOrder;
import com.mes.scheduler.entity.QualityCheck;
import com.mes.scheduler.entity.SchedResult;
import com.mes.scheduler.entity.SchedResultItem;
import com.mes.scheduler.entity.SchedTask;
import com.mes.scheduler.entity.WorkOrder;
import com.mes.scheduler.entity.WorkReport;
import com.mes.scheduler.mapper.DispatchMapper;
import com.mes.scheduler.mapper.InventoryInMapper;
import com.mes.scheduler.mapper.MesOrderMapper;
import com.mes.scheduler.mapper.QualityCheckMapper;
import com.mes.scheduler.mapper.SchedResultItemMapper;
import com.mes.scheduler.mapper.SchedResultMapper;
import com.mes.scheduler.mapper.SchedTaskMapper;
import com.mes.scheduler.mapper.WorkOrderMapper;
import com.mes.scheduler.mapper.WorkReportMapper;
import com.mes.scheduler.service.ProductionService;
import com.mes.scheduler.vo.CheckedVO;
import com.mes.scheduler.vo.DispatchVO;
import com.mes.scheduler.vo.InboundRecordVO;
import com.mes.scheduler.vo.PayrollRowVO;
import com.mes.scheduler.vo.PendingCheckVO;
import com.mes.scheduler.vo.PayrollDetailVO;
import com.mes.scheduler.vo.PendingInboundVO;
import com.mes.scheduler.vo.ReportRecordVO;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.Time;
import java.time.LocalTime;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 生产执行链路实现。每个动作都先校验上游单据：
 * 派工来自排产明细、报工不超派工、质检全检、入库等于质检合格、工资只算合格。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ProductionServiceImpl implements ProductionService {

    private final SchedTaskMapper taskMapper;
    private final SchedResultMapper resultMapper;
    private final SchedResultItemMapper itemMapper;
    private final WorkOrderMapper workOrderMapper;
    private final DispatchMapper dispatchMapper;
    private final WorkReportMapper reportMapper;
    private final QualityCheckMapper checkMapper;
    private final InventoryInMapper inventoryMapper;
    private final MesOrderMapper orderMapper;
    private final JdbcTemplate jdbc;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public int dispatchFromTask(Long taskId) {
        SchedTask task = taskMapper.selectById(taskId);
        if (task == null) {
            throw BizException.paramInvalid("排产任务不存在：" + taskId);
        }
        SchedResult result = resultMapper.selectOne(new LambdaQueryWrapper<SchedResult>()
                .eq(SchedResult::getTaskId, taskId)
                .eq(SchedResult::getPublishStatus, 1)
                .orderByDesc(SchedResult::getId)
                .last("LIMIT 1"));
        if (result == null) {
            throw BizException.paramInvalid("任务尚未执行排产，不能派工");
        }
        List<SchedResultItem> items = itemMapper.selectList(new LambdaQueryWrapper<SchedResultItem>()
                .eq(SchedResultItem::getResultId, result.getId()));
        Map<Long, WorkOrder> orders = new HashMap<>();
        workOrderMapper.selectList(null).forEach(w -> orders.put(w.getId(), w));

        int created = 0;
        for (SchedResultItem item : items) {
            // 同一工单同一工序只派工一次：任务重跑产生的新明细不再重复派工
            Long exists = dispatchMapper.selectCount(new LambdaQueryWrapper<Dispatch>()
                    .eq(Dispatch::getWorkOrderId, item.getWorkOrderId())
                    .eq(Dispatch::getProcessId, item.getProcessId()));
            if (exists != null && exists > 0) {
                continue;
            }
            WorkOrder wo = orders.get(item.getWorkOrderId());
            Dispatch d = new Dispatch();
            d.setDispatchNo(nextNo("DP", "t_dispatch"));
            d.setTaskId(taskId);
            d.setResultItemId(item.getId());
            d.setWorkOrderId(item.getWorkOrderId());
            d.setProcessId(item.getProcessId());
            d.setEquipId(item.getEquipId());
            d.setEmployeeNo(item.getEmployeeNo() == null ? "E003" : item.getEmployeeNo());
            d.setPlanStart(item.getPlanStart());
            d.setPlanEnd(item.getPlanEnd());
            d.setQty(wo == null ? 0 : wo.getQty());
            d.setStatus(0);
            d.setCreateTime(LocalDateTime.now());
            dispatchMapper.insert(d);
            created++;
        }
        log.info("派工生成 taskId={} 新增={} 条", taskId, created);
        return created;
    }

    @Override
    public List<DispatchVO> listDispatch(Long taskId) {
        return dispatchMapper.selectByTask(taskId);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public String report(ReportCreateDTO dto) {
        return report(dto, null);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public String report(ReportCreateDTO dto, String employeeScope) {
        Dispatch d = dispatchMapper.selectById(dto.getDispatchId());
        if (d == null) {
            throw BizException.paramInvalid("派工单不存在：" + dto.getDispatchId());
        }
        if (employeeScope != null && !employeeScope.equals(d.getEmployeeNo())) {
            throw BizException.paramInvalid("只能为本人（" + employeeScope + "）的派工单报工");
        }
        int good = nvl(dto.getGoodQty());
        int defect = nvl(dto.getDefectQty());
        int scrap = nvl(dto.getScrapQty());
        int total = good + defect + scrap;
        if (total <= 0) {
            throw BizException.paramInvalid("报工数量必须大于 0");
        }
        int reported = reportMapper.sumReported(d.getId());
        if (reported + total > d.getQty()) {
            throw BizException.paramInvalid("报工数量超过派工数量：已报 " + reported
                    + "，本次 " + total + "，派工 " + d.getQty());
        }
        BigDecimal hours = dto.getWorkHours();
        if (hours == null || hours.compareTo(BigDecimal.ZERO) <= 0) {
            throw BizException.paramInvalid("报工工时必须大于 0");
        }
        int exFlag = dto.getExceptionFlag() == null ? 0 : dto.getExceptionFlag();
        if (exFlag == 1 && (dto.getExceptionNote() == null || dto.getExceptionNote().isBlank())) {
            throw BizException.paramInvalid("标记异常时必须填写异常说明");
        }
        LocalDateTime now = LocalDateTime.now();
        WorkReport r = new WorkReport();
        r.setReportNo(nextNo("RP", "t_work_report"));
        r.setDispatchId(d.getId());
        r.setGoodQty(good);
        r.setDefectQty(defect);
        r.setScrapQty(scrap);
        r.setWorkHours(hours.setScale(2, RoundingMode.HALF_UP));
        r.setShiftCode(resolveShift(now));
        r.setExceptionFlag(exFlag);
        r.setExceptionNote(exFlag == 1 ? dto.getExceptionNote().trim() : null);
        // 报工即锁价：记录当时工价与金额，后续改价只影响新报工
        BigDecimal price = currentPrice(d.getProcessId());
        r.setUnitPrice(price);
        r.setAmount(price.multiply(BigDecimal.valueOf(good)).setScale(2, RoundingMode.HALF_UP));
        r.setReporter(employeeScope != null ? employeeScope : dto.getReporter());
        r.setReportTime(now);
        r.setChecked(0);
        reportMapper.insert(r);

        d.setStatus(reported + total >= d.getQty() ? 2 : 1);
        dispatchMapper.updateById(d);
        audit("REPORT", "报工 " + r.getReportNo() + " 派工 " + d.getDispatchNo()
                + " 数量 " + total + " 工时 " + r.getWorkHours() + " 班次 " + r.getShiftCode(), dto.getReporter());
        log.info("报工完成 派工={} 报工单={} 数量={} 工时={} 班次={}", d.getDispatchNo(), r.getReportNo(), total,
                r.getWorkHours(), r.getShiftCode());
        return r.getReportNo();
    }

    @Override
    public List<PendingCheckVO> pendingCheck() {
        return reportMapper.selectPendingCheck();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public String check(CheckCreateDTO dto) {
        WorkReport r = reportMapper.selectById(dto.getReportId());
        if (r == null) {
            throw BizException.paramInvalid("报工单不存在：" + dto.getReportId());
        }
        if (Integer.valueOf(1).equals(r.getChecked())) {
            throw BizException.paramInvalid("该报工单已质检，不能重复开检");
        }
        int should = r.getGoodQty() + r.getDefectQty();
        int pass = dto.getPassQty() == null ? 0 : dto.getPassQty();
        int fail = dto.getFailQty() == null ? 0 : dto.getFailQty();
        if (pass + fail != should) {
            throw BizException.paramInvalid("质检数量不守恒：送检 " + should
                    + "，合格 " + pass + "，不合格 " + fail);
        }
        QualityCheck q = new QualityCheck();
        q.setCheckNo(nextNo("QC", "t_quality_check"));
        q.setReportId(r.getId());
        q.setCheckQty(should);
        q.setPassQty(pass);
        q.setFailQty(fail);
        q.setDefectReason(dto.getDefectReason());
        q.setChecker(dto.getChecker());
        q.setCheckTime(LocalDateTime.now());
        checkMapper.insert(q);

        r.setChecked(1);
        reportMapper.updateById(r);
        audit("CHECK", "质检 " + q.getCheckNo() + " 报工单 " + r.getReportNo()
                + " 送检 " + should + " 合格 " + pass + " 不合格 " + fail, dto.getChecker());
        log.info("质检完成 报工单={} 送检={} 合格={} 不合格={}", r.getReportNo(), should, pass, fail);
        return q.getCheckNo();
    }

    @Override
    public List<PendingInboundVO> pendingInbound() {
        return checkMapper.selectPendingInbound();
    }

    @Override
    public List<CheckedVO> checkedList() {
        return checkMapper.selectChecked();
    }

    @Override
    public List<InboundRecordVO> inboundRecords() {
        return inventoryMapper.selectInboundRecords();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public String inbound(InboundCreateDTO dto) {
        QualityCheck q = checkMapper.selectById(dto.getCheckId());
        if (q == null) {
            throw BizException.paramInvalid("质检单不存在：" + dto.getCheckId());
        }
        Long exists = inventoryMapper.selectCount(new LambdaQueryWrapper<InventoryIn>()
                .eq(InventoryIn::getCheckId, q.getId()));
        if (exists != null && exists > 0) {
            throw BizException.paramInvalid("该质检单已入库，不能重复入库");
        }
        int qty = dto.getQty() == null ? q.getPassQty() : dto.getQty();
        if (qty <= 0 || qty > q.getPassQty()) {
            throw BizException.paramInvalid("入库数量必须大于 0 且不超过质检合格数 " + q.getPassQty());
        }
        InventoryIn in = new InventoryIn();
        in.setInNo(nextNo("IN", "t_inventory_in"));
        in.setCheckId(q.getId());
        in.setItemType("成品");
        in.setQty(qty);
        in.setWarehouse(dto.getWarehouse());
        in.setInTime(LocalDateTime.now());
        inventoryMapper.insert(in);

        // 回写订单完工进度：入库动作是订单交付的唯一来源
        WorkReport r = reportMapper.selectById(q.getReportId());
        Dispatch d = dispatchMapper.selectById(r.getDispatchId());
        WorkOrder wo = workOrderMapper.selectById(d.getWorkOrderId());
        // 只有末道工序（包装）入库才算订单交付，中间工序入库属于在制品转移
        Integer seq = jdbc.queryForObject(
                "SELECT seq_no FROM t_process WHERE id = ?", Integer.class, d.getProcessId());
        Integer maxSeq = wo == null ? null : jdbc.queryForObject(
                "SELECT MAX(seq_no) FROM t_process WHERE work_order_id = ?", Integer.class, wo.getId());
        boolean lastProcess = seq != null && maxSeq != null && seq.equals(maxSeq);
        if (lastProcess && wo != null && wo.getOrderId() != null) {
            MesOrder order = orderMapper.selectById(wo.getOrderId());
            if (order != null) {
                order.setDeliveredQty(order.getDeliveredQty() + qty);
                if (order.getDeliveredQty() >= order.getTotalQty()) {
                    order.setStatus(1);
                }
                orderMapper.updateById(order);
            }
        }
        audit("INBOUND", "入库 " + in.getInNo() + " 质检单 " + q.getCheckNo() + " 数量 " + qty, dto.getWarehouse());
        log.info("入库完成 质检单={} 入库单={} 数量={}", q.getCheckNo(), in.getInNo(), qty);
        return in.getInNo();
    }

    @Override
    public List<PayrollRowVO> payroll() {
        return payroll(null, null, null, null);
    }

    @Override
    public List<ReportRecordVO> listReports(String workOrderNo, String employeeNo, String shiftCode,
                                            String from, String to, Integer exceptionOnly) {
        StringBuilder sql = new StringBuilder("""
                SELECT r.id, r.report_no, o.order_no, w.work_order_no, p.process_name, e.equip_code,
                       d.employee_no,
                       (SELECT MAX(es.employee_name) FROM t_employee_skill es
                         WHERE es.employee_no = d.employee_no) AS employee_name,
                       r.good_qty, r.defect_qty, r.scrap_qty, r.work_hours, r.reporter,
                       r.shift_code, r.report_time, r.exception_flag, r.exception_note, r.checked,
                       IFNULL(r.unit_price, 0) AS unit_price,
                       IFNULL(r.amount, 0) AS amount
                FROM t_work_report r
                JOIN t_dispatch d ON d.id = r.dispatch_id
                JOIN t_work_order w ON w.id = d.work_order_id
                LEFT JOIN t_order o ON o.id = w.order_id
                JOIN t_process p ON p.id = d.process_id
                JOIN t_equipment e ON e.id = d.equip_id
                WHERE 1 = 1""");
        List<Object> args = new ArrayList<>();
        if (notBlank(workOrderNo)) { sql.append(" AND w.work_order_no = ?"); args.add(workOrderNo); }
        if (notBlank(employeeNo)) { sql.append(" AND d.employee_no = ?"); args.add(employeeNo); }
        if (notBlank(shiftCode)) { sql.append(" AND r.shift_code = ?"); args.add(shiftCode); }
        appendTimeRange(sql, args, from, to);
        if (exceptionOnly != null && exceptionOnly == 1) { sql.append(" AND r.exception_flag = 1"); }
        sql.append(" ORDER BY r.report_time DESC, r.id DESC LIMIT 500");
        return jdbc.query(sql.toString(), (rs, i) -> {
            ReportRecordVO v = new ReportRecordVO();
            v.setId(rs.getLong("id"));
            v.setReportNo(rs.getString("report_no"));
            v.setOrderNo(rs.getString("order_no"));
            v.setWorkOrderNo(rs.getString("work_order_no"));
            v.setProcessName(rs.getString("process_name"));
            v.setEquipCode(rs.getString("equip_code"));
            v.setEmployeeNo(rs.getString("employee_no"));
            v.setEmployeeName(rs.getString("employee_name"));
            v.setGoodQty(rs.getInt("good_qty"));
            v.setDefectQty(rs.getInt("defect_qty"));
            v.setScrapQty(rs.getInt("scrap_qty"));
            v.setWorkHours(rs.getBigDecimal("work_hours"));
            v.setReporter(rs.getString("reporter"));
            v.setShiftCode(rs.getString("shift_code"));
            v.setReportTime(rs.getTimestamp("report_time").toLocalDateTime());
            v.setExceptionFlag(rs.getInt("exception_flag"));
            v.setExceptionNote(rs.getString("exception_note"));
            v.setChecked(rs.getInt("checked"));
            v.setUnitPrice(rs.getBigDecimal("unit_price"));
            v.setAmount(rs.getBigDecimal("amount"));
            return v;
        }, args.toArray());
    }

    @Override
    public List<PayrollRowVO> payroll(String employeeNo, String shiftCode, String from, String to) {
        StringBuilder sql = new StringBuilder("""
                SELECT d.employee_no,
                       (SELECT MAX(es.employee_name) FROM t_employee_skill es
                         WHERE es.employee_no = d.employee_no) AS employee_name,
                       SUM(r.good_qty) AS good_qty, SUM(r.defect_qty) AS defect_qty,
                       SUM(r.scrap_qty) AS scrap_qty, SUM(IFNULL(r.work_hours, 0)) AS work_hours,
                       ROUND(SUM(IFNULL(r.amount, 0)), 2) AS amount
                FROM t_work_report r
                JOIN t_dispatch d ON d.id = r.dispatch_id
                JOIN t_process p ON p.id = d.process_id
                WHERE 1 = 1""");
        List<Object> args = new ArrayList<>();
        appendPayrollFilters(sql, args, employeeNo, shiftCode, from, to);
        sql.append(" GROUP BY d.employee_no ORDER BY amount DESC");
        return jdbc.query(sql.toString(), (rs, i) -> {
            PayrollRowVO v = new PayrollRowVO();
            v.setEmployeeNo(rs.getString("employee_no"));
            v.setEmployeeName(rs.getString("employee_name"));
            v.setGoodQty(rs.getInt("good_qty"));
            v.setDefectQty(rs.getInt("defect_qty"));
            v.setScrapQty(rs.getInt("scrap_qty"));
            v.setWorkHours(rs.getBigDecimal("work_hours"));
            v.setAmount(rs.getBigDecimal("amount"));
            return v;
        }, args.toArray());
    }

    @Override
    public List<PayrollDetailVO> payrollDetails(String employeeNo, String shiftCode, String from, String to) {
        StringBuilder sql = new StringBuilder("""
                SELECT r.report_no, d.employee_no,
                       (SELECT MAX(es.employee_name) FROM t_employee_skill es
                         WHERE es.employee_no = d.employee_no) AS employee_name,
                       w.work_order_no, p.process_name, r.good_qty, r.work_hours,
                       r.shift_code, r.report_time, IFNULL(r.unit_price, 0) AS unit_price,
                       IFNULL(r.amount, 0) AS amount
                FROM t_work_report r
                JOIN t_dispatch d ON d.id = r.dispatch_id
                JOIN t_work_order w ON w.id = d.work_order_id
                JOIN t_process p ON p.id = d.process_id
                WHERE 1 = 1""");
        List<Object> args = new ArrayList<>();
        appendPayrollFilters(sql, args, employeeNo, shiftCode, from, to);
        sql.append(" ORDER BY r.report_time DESC, r.id DESC LIMIT 500");
        return jdbc.query(sql.toString(), (rs, i) -> {
            PayrollDetailVO v = new PayrollDetailVO();
            v.setReportNo(rs.getString("report_no"));
            v.setEmployeeNo(rs.getString("employee_no"));
            v.setEmployeeName(rs.getString("employee_name"));
            v.setWorkOrderNo(rs.getString("work_order_no"));
            v.setProcessName(rs.getString("process_name"));
            v.setGoodQty(rs.getInt("good_qty"));
            v.setWorkHours(rs.getBigDecimal("work_hours"));
            v.setShiftCode(rs.getString("shift_code"));
            v.setReportTime(rs.getTimestamp("report_time").toLocalDateTime());
            v.setUnitPrice(rs.getBigDecimal("unit_price"));
            v.setAmount(rs.getBigDecimal("amount"));
            return v;
        }, args.toArray());
    }

    @Override
    @Cacheable(value = "pieceRates", key = "'all'")
    public List<java.util.Map<String, Object>> pieceRates() {
        return jdbc.queryForList("""
                SELECT p.process_code, MIN(p.process_name) AS process_name,
                       IFNULL(pr.unit_price, 0) AS unit_price
                FROM t_process p
                LEFT JOIN t_piece_rate pr ON pr.process_code = p.process_code
                GROUP BY p.process_code, pr.unit_price
                ORDER BY p.process_code""");
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    @CacheEvict(value = "pieceRates", allEntries = true)
    public void updatePieceRate(String processCode, BigDecimal unitPrice) {
        if (unitPrice == null || unitPrice.compareTo(BigDecimal.ZERO) <= 0
                || unitPrice.compareTo(new BigDecimal("9999")) > 0) {
            throw BizException.paramInvalid("工价必须在 0 到 9999 之间");
        }
        String name = jdbc.query("SELECT MIN(process_name) FROM t_process WHERE process_code = ?",
                rs -> rs.next() ? rs.getString(1) : null, processCode);
        if (name == null) {
            throw BizException.paramInvalid("工序不存在：" + processCode);
        }
        int rows = jdbc.update("UPDATE t_piece_rate SET unit_price = ?, process_name = ? WHERE process_code = ?",
                unitPrice.setScale(2, RoundingMode.HALF_UP), name, processCode);
        if (rows == 0) {
            jdbc.update("INSERT INTO t_piece_rate (process_code, process_name, unit_price) VALUES (?, ?, ?)",
                    processCode, name, unitPrice.setScale(2, RoundingMode.HALF_UP));
        }
        audit("PRICE", "修改工价 " + processCode + " -> " + unitPrice, "admin");
        log.info("计件工价变更 {} -> {}", processCode, unitPrice);
    }

    @Override
    public List<java.util.Map<String, Object>> auditLogs() {
        return jdbc.queryForList("SELECT id, oper_type, detail, operator, create_time "
                + "FROM t_oper_log ORDER BY id DESC LIMIT 100");
    }

    private void appendPayrollFilters(StringBuilder sql, List<Object> args,
                                      String employeeNo, String shiftCode, String from, String to) {
        if (notBlank(employeeNo)) { sql.append(" AND d.employee_no = ?"); args.add(employeeNo); }
        if (notBlank(shiftCode)) { sql.append(" AND r.shift_code = ?"); args.add(shiftCode); }
        appendTimeRange(sql, args, from, to);
    }

    private void appendTimeRange(StringBuilder sql, List<Object> args, String from, String to) {
        if (notBlank(from)) { sql.append(" AND r.report_time >= ?"); args.add(normTime(from, false)); }
        if (notBlank(to)) { sql.append(" AND r.report_time <= ?"); args.add(normTime(to, true)); }
    }

    private String normTime(String s, boolean end) {
        String t = s.trim().replace('T', ' ');
        return t.length() <= 10 ? t + (end ? " 23:59:59" : " 00:00:00") : t;
    }

    private boolean notBlank(String s) {
        return s != null && !s.isBlank();
    }

    private String resolveShift(LocalDateTime t) {
        LocalTime lt = t.toLocalTime();
        for (java.util.Map<String, Object> row : jdbc.queryForList(
                "SELECT shift_code, start_time, end_time, cross_day FROM t_shift ORDER BY id")) {
            LocalTime st = toLocalTime(row.get("start_time"));
            LocalTime et = toLocalTime(row.get("end_time"));
            int cross = ((Number) row.get("cross_day")).intValue();
            boolean in = cross == 0
                    ? (!lt.isBefore(st) && lt.isBefore(et))
                    : (!lt.isBefore(st) || lt.isBefore(et));
            if (in) {
                return String.valueOf(row.get("shift_code"));
            }
        }
        return "DAY";
    }

    private LocalTime toLocalTime(Object v) {
        if (v instanceof Time time) {
            return time.toLocalTime();
        }
        return LocalTime.parse(v.toString());
    }

    private BigDecimal currentPrice(Long processId) {
        BigDecimal p = jdbc.query("SELECT IFNULL(pr.unit_price, 0) FROM t_process p "
                        + "LEFT JOIN t_piece_rate pr ON pr.process_code = p.process_code WHERE p.id = ?",
                rs -> rs.next() ? rs.getBigDecimal(1) : BigDecimal.ZERO, processId);
        return p == null ? BigDecimal.ZERO : p;
    }

    private void audit(String type, String detail, String operator) {
        try {
            jdbc.update("INSERT INTO t_oper_log (oper_type, detail, operator) VALUES (?, ?, ?)",
                    type, detail.length() > 480 ? detail.substring(0, 480) : detail, operator);
        } catch (Exception e) {
            log.warn("审计日志写入失败 {}", e.getMessage());
        }
    }

    @Override
    public Map<String, Object> summary() {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("order", jdbc.queryForMap(
                "SELECT COUNT(*) cnt, IFNULL(SUM(total_qty),0) total, IFNULL(SUM(delivered_qty),0) delivered FROM t_order"));
        m.put("workOrder", jdbc.queryForMap(
                "SELECT COUNT(*) cnt, IFNULL(SUM(qty),0) total FROM t_work_order"));
        m.put("dispatch", jdbc.queryForMap(
                "SELECT COUNT(*) cnt, IFNULL(SUM(qty),0) total, SUM(status=2) done FROM t_dispatch"));
        m.put("report", jdbc.queryForMap(
                "SELECT COUNT(*) cnt, IFNULL(SUM(good_qty),0) good, IFNULL(SUM(defect_qty),0) defect, IFNULL(SUM(scrap_qty),0) scrap FROM t_work_report"));
        m.put("check", jdbc.queryForMap(
                "SELECT COUNT(*) cnt, IFNULL(SUM(pass_qty),0) pass, IFNULL(SUM(fail_qty),0) fail FROM t_quality_check"));
        m.put("inventory", jdbc.queryForMap(
                "SELECT COUNT(*) cnt, IFNULL(SUM(qty),0) qty FROM t_inventory_in"));
        BigDecimal payroll = jdbc.queryForObject(
                "SELECT IFNULL(SUM(IFNULL(r.amount, 0)), 0) FROM t_work_report r", BigDecimal.class);
        m.put("payrollTotal", payroll);
        m.put("orders", jdbc.queryForList(
                "SELECT order_no AS orderNo, total_qty AS total, delivered_qty AS delivered, status "
                        + "FROM t_order ORDER BY id"));
        return m;
    }

    @Override
    public List<Map<String, Object>> chain(String workOrderNo) {
        WorkOrder wo = workOrderMapper.selectOne(new LambdaQueryWrapper<WorkOrder>()
                .eq(WorkOrder::getWorkOrderNo, workOrderNo).last("LIMIT 1"));
        if (wo == null) {
            throw BizException.orderNotFound(workOrderNo);
        }
        List<Map<String, Object>> rows = new ArrayList<>();
        MesOrder order = wo.getOrderId() == null ? null : orderMapper.selectById(wo.getOrderId());
        if (order != null) {
            rows.add(event("订单", order.getOrderNo(), order.getTotalQty(),
                    String.valueOf(order.getOrderDate()), order.getStatus() == 1 ? "已完成" : "进行中"));
        }
        rows.add(event("工单", wo.getWorkOrderNo(), wo.getQty(),
                String.valueOf(wo.getDueDate()), wo.getOrderStatus() == 3 ? "已完工" : "已下达"));

        for (DispatchVO d : dispatchMapper.selectByWorkOrder(wo.getId())) {
            rows.add(event("派工", d.getDispatchNo(), d.getQty(),
                    String.valueOf(d.getPlanStart()), statusText(d.getStatus())));
            List<WorkReport> reports = reportMapper.selectList(new LambdaQueryWrapper<WorkReport>()
                    .eq(WorkReport::getDispatchId, d.getId()));
            for (WorkReport r : reports) {
                rows.add(event("报工", r.getReportNo(),
                        r.getGoodQty() + r.getDefectQty() + r.getScrapQty(),
                        String.valueOf(r.getReportTime()),
                        "合格 " + r.getGoodQty() + " / 不良 " + r.getDefectQty() + " / 报废 " + r.getScrapQty()));
                QualityCheck q = checkMapper.selectOne(new LambdaQueryWrapper<QualityCheck>()
                        .eq(QualityCheck::getReportId, r.getId()).last("LIMIT 1"));
                if (q != null) {
                    rows.add(event("质检", q.getCheckNo(), q.getCheckQty(),
                            String.valueOf(q.getCheckTime()),
                            "合格 " + q.getPassQty() + " / 不合格 " + q.getFailQty()));
                    InventoryIn in = inventoryMapper.selectOne(new LambdaQueryWrapper<InventoryIn>()
                            .eq(InventoryIn::getCheckId, q.getId()).last("LIMIT 1"));
                    if (in != null) {
                        rows.add(event("入库", in.getInNo(), in.getQty(),
                                String.valueOf(in.getInTime()), in.getWarehouse()));
                    }
                }
            }
        }
        return rows;
    }

    private Map<String, Object> event(String node, String docNo, Integer qty, String time, String status) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("node", node);
        m.put("docNo", docNo);
        m.put("qty", qty);
        m.put("time", time);
        m.put("status", status);
        return m;
    }

    private String statusText(Integer s) {
        if (s == null) {
            return "待报工";
        }
        return switch (s) {
            case 1 -> "部分报工";
            case 2 -> "已完工";
            default -> "待报工";
        };
    }

    private int nvl(Integer v) {
        return v == null ? 0 : v;
    }

    /** 单号：前缀 + 日期 + 当天序号，如 DP-20261209-001 */
    private String nextNo(String prefix, String table) {
        String day = LocalDate.now().format(DateTimeFormatter.BASIC_ISO_DATE);
        Integer count = jdbc.queryForObject(
                "SELECT COUNT(*) FROM " + table + " WHERE " + noColumn(table) + " LIKE ?",
                Integer.class, prefix + "-" + day + "%");
        return prefix + "-" + day + "-" + String.format("%03d", (count == null ? 0 : count) + 1);
    }

    private String noColumn(String table) {
        return switch (table) {
            case "t_dispatch" -> "dispatch_no";
            case "t_work_report" -> "report_no";
            case "t_quality_check" -> "check_no";
            default -> "in_no";
        };
    }
}
