package com.mes.scheduler.controller;

import com.mes.scheduler.common.R;
import com.mes.scheduler.dto.CheckCreateDTO;
import com.mes.scheduler.dto.InboundCreateDTO;
import com.mes.scheduler.dto.ReportCreateDTO;
import com.mes.scheduler.service.ProductionService;
import com.github.benmanes.caffeine.cache.stats.CacheStats;
import org.springframework.cache.CacheManager;
import com.mes.scheduler.vo.CheckedVO;
import com.mes.scheduler.vo.DispatchVO;
import com.mes.scheduler.vo.InboundRecordVO;
import com.mes.scheduler.vo.PayrollDetailVO;
import com.mes.scheduler.vo.PayrollRowVO;
import com.mes.scheduler.vo.ReportRecordVO;
import com.mes.scheduler.vo.PendingCheckVO;
import com.mes.scheduler.vo.PendingInboundVO;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

/**
 * 生产执行接口：派工、报工、质检、入库、薪资、报表。
 * 每个接口只做参数接收与统一返回，数量校验与事务在 Service。
 */
@Slf4j
@RestController
@RequestMapping("/api/production")
@RequiredArgsConstructor
public class ProductionController {

    private final ProductionService productionService;
    private final CacheManager cacheManager;

    /** 由排产结果生成派工单 */
    @PostMapping("/dispatch/{taskId}")
    public R<Integer> dispatch(@PathVariable Long taskId) {
        int created = productionService.dispatchFromTask(taskId);
        return R.ok(created);
    }

    /** 派工单列表，可按任务过滤；工人账号只看本人派工 */
    @GetMapping("/dispatch")
    public R<List<DispatchVO>> dispatchList(@RequestParam(required = false) Long taskId,
                                            jakarta.servlet.http.HttpServletRequest req) {
        List<DispatchVO> list = productionService.listDispatch(taskId);
        String scope = workerScope(req);
        if (scope != null) {
            list.removeIf(d -> !scope.equals(d.getEmployeeNo()));
        }
        return R.ok(list);
    }

    /** 报工：工人账号只能报本人派工单，报工人强制为本人 */
    @PostMapping("/report")
    public R<String> report(@Valid @RequestBody ReportCreateDTO dto,
                            jakarta.servlet.http.HttpServletRequest req) {
        return R.ok(productionService.report(dto, workerScope(req)));
    }

    private String workerScope(jakarta.servlet.http.HttpServletRequest req) {
        return "WORKER".equals(req.getAttribute("role"))
                ? (String) req.getAttribute("employeeNo") : null;
    }

    /** 待质检列表 */
    @GetMapping("/pending-check")
    public R<List<PendingCheckVO>> pendingCheck() {
        return R.ok(productionService.pendingCheck());
    }

    /** 质检 */
    @PostMapping("/check")
    public R<String> check(@Valid @RequestBody CheckCreateDTO dto) {
        return R.ok(productionService.check(dto));
    }

    /** 待入库列表 */
    @GetMapping("/pending-inbound")
    public R<List<PendingInboundVO>> pendingInbound() {
        return R.ok(productionService.pendingInbound());
    }

    /** 已质检记录（含是否已入库） */
    @GetMapping("/checked")
    public R<List<CheckedVO>> checked() {
        return R.ok(productionService.checkedList());
    }

    /** 已入库记录 */
    @GetMapping("/inbound-list")
    public R<List<InboundRecordVO>> inboundList() {
        return R.ok(productionService.inboundRecords());
    }

    /** 入库并回写订单进度 */
    @PostMapping("/inbound")
    public R<String> inbound(@Valid @RequestBody InboundCreateDTO dto) {
        return R.ok(productionService.inbound(dto));
    }

    /** 报工记录查询：工单、员工、班次、时间段、仅异常 */
    @GetMapping("/reports")
    public R<List<ReportRecordVO>> reports(
            @RequestParam(required = false) String workOrderNo,
            @RequestParam(required = false) String employeeNo,
            @RequestParam(required = false) String shiftCode,
            @RequestParam(required = false) String from,
            @RequestParam(required = false) String to,
            @RequestParam(required = false) Integer exceptionOnly,
            jakarta.servlet.http.HttpServletRequest req) {
        String scope = workerScope(req);
        if (scope != null) {
            employeeNo = scope;
        }
        return R.ok(productionService.listReports(workOrderNo, employeeNo, shiftCode, from, to, exceptionOnly));
    }

    /** 薪资汇总：按人员 / 班次 / 时间段过滤（只做计件） */
    @GetMapping("/payroll")
    public R<List<PayrollRowVO>> payroll(
            @RequestParam(required = false) String employeeNo,
            @RequestParam(required = false) String shiftCode,
            @RequestParam(required = false) String from,
            @RequestParam(required = false) String to,
            jakarta.servlet.http.HttpServletRequest req) {
        String scope = workerScope(req);
        if (scope != null) {
            employeeNo = scope;
        }
        return R.ok(productionService.payroll(employeeNo, shiftCode, from, to));
    }

    /** 薪资明细：每条报工对应一行计件结果 */
    @GetMapping("/payroll/details")
    public R<List<PayrollDetailVO>> payrollDetails(
            @RequestParam(required = false) String employeeNo,
            @RequestParam(required = false) String shiftCode,
            @RequestParam(required = false) String from,
            @RequestParam(required = false) String to,
            jakarta.servlet.http.HttpServletRequest req) {
        String scope = workerScope(req);
        if (scope != null) {
            employeeNo = scope;
        }
        return R.ok(productionService.payrollDetails(employeeNo, shiftCode, from, to));
    }

    /** 计件工价列表 */
    @GetMapping("/piece-rates")
    public R<List<Map<String, Object>>> pieceRates() {
        return R.ok(productionService.pieceRates());
    }

    /** 修改计件工价（只做计件） */
    @PutMapping("/piece-rates/{processCode}")
    public R<Void> updatePieceRate(@PathVariable String processCode, @RequestBody Map<String, Object> body,
                                   jakarta.servlet.http.HttpServletRequest req) {
        if (!"ADMIN".equals(req.getAttribute("role"))) {
            return R.fail(40301, "仅管理员可修改工价");
        }
        Object v = body.get("unitPrice");
        if (v == null) {
            return R.fail(40003, "unitPrice 不能为空");
        }
        productionService.updatePieceRate(processCode, new BigDecimal(v.toString()));
        return R.ok(null);
    }

    /** 操作审计日志 */
    @GetMapping("/audit-logs")
    public R<List<Map<String, Object>>> auditLogs() {
        return R.ok(productionService.auditLogs());
    }

    /** 缓存命中统计：给性能优化提供证据 */
    @GetMapping("/cache-stats")
    public R<Map<String, Object>> cacheStats() {
        Map<String, Object> out = new java.util.LinkedHashMap<>();
        cacheManager.getCacheNames().forEach(name -> {
            var cache = cacheManager.getCache(name);
            if (cache instanceof org.springframework.cache.caffeine.CaffeineCache cc) {
                CacheStats st = cc.getNativeCache().stats();
                Map<String, Object> m = new java.util.LinkedHashMap<>();
                m.put("hitCount", st.hitCount());
                m.put("missCount", st.missCount());
                m.put("hitRate", String.format("%.1f%%", st.hitRate() * 100));
                out.put(name, m);
            }
        });
        return R.ok(out);
    }

    /** 报表总览：订单、工单、派工、报工、质检、入库、工资 */
    @GetMapping("/summary")
    public R<Map<String, Object>> summary() {
        return R.ok(productionService.summary());
    }

    /** 单张工单的全链路追溯 */
    @GetMapping("/chain")
    public R<List<Map<String, Object>>> chain(@RequestParam String workOrderNo) {
        return R.ok(productionService.chain(workOrderNo));
    }
}
