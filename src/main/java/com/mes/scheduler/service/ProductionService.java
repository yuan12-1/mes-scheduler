package com.mes.scheduler.service;

import com.mes.scheduler.dto.CheckCreateDTO;
import com.mes.scheduler.dto.InboundCreateDTO;
import com.mes.scheduler.dto.ReportCreateDTO;
import com.mes.scheduler.vo.CheckedVO;
import com.mes.scheduler.vo.DispatchVO;
import com.mes.scheduler.vo.InboundRecordVO;
import com.mes.scheduler.vo.PayrollDetailVO;
import com.mes.scheduler.vo.PayrollRowVO;
import com.mes.scheduler.vo.ReportRecordVO;
import com.mes.scheduler.vo.PendingCheckVO;
import com.mes.scheduler.vo.PendingInboundVO;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

/**
 * 生产执行链路：派工 → 报工 → 质检 → 入库 → 薪资 → 报表。
 * 每一步都校验上游单据，数量不得超过上游，保证链路可对账。
 */
public interface ProductionService {

    /** 由排产明细生成派工单，返回新增条数 */
    int dispatchFromTask(Long taskId);

    List<DispatchVO> listDispatch(Long taskId);

    String report(ReportCreateDTO dto);

    /** 报工（工人账号限定本人派工单并强制报工人为本人） */
    String report(ReportCreateDTO dto, String employeeScope);

    List<PendingCheckVO> pendingCheck();

    String check(CheckCreateDTO dto);

    List<PendingInboundVO> pendingInbound();

    /** 已质检记录 */
    List<CheckedVO> checkedList();

    /** 已入库记录 */
    List<InboundRecordVO> inboundRecords();

    String inbound(InboundCreateDTO dto);

    List<PayrollRowVO> payroll();

    /** 报工记录查询：工单、员工、班次、时间段、仅异常 */
    List<ReportRecordVO> listReports(String workOrderNo, String employeeNo, String shiftCode,
                                     String from, String to, Integer exceptionOnly);

    /** 薪资汇总：按人员 / 班次 / 时间段过滤 */
    List<PayrollRowVO> payroll(String employeeNo, String shiftCode, String from, String to);

    /** 薪资明细：每条报工一行 */
    List<PayrollDetailVO> payrollDetails(String employeeNo, String shiftCode, String from, String to);

    /** 计件工价列表 */
    List<Map<String, Object>> pieceRates();

    /** 修改计件工价（不存在则新增） */
    void updatePieceRate(String processCode, BigDecimal unitPrice);

    /** 操作审计日志 */
    List<Map<String, Object>> auditLogs();

    Map<String, Object> summary();

    List<Map<String, Object>> chain(String workOrderNo);
}
