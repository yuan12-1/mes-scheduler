package com.mes.scheduler.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.mes.scheduler.entity.WorkReport;
import com.mes.scheduler.vo.PayrollRowVO;
import com.mes.scheduler.vo.PendingCheckVO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

@Mapper
public interface WorkReportMapper extends BaseMapper<WorkReport> {

    /** 某派工单已报工总数（合格 + 不良 + 报废），用于超报校验 */
    @Select("SELECT IFNULL(SUM(good_qty + defect_qty + scrap_qty), 0) FROM t_work_report WHERE dispatch_id = #{dispatchId}")
    int sumReported(@Param("dispatchId") Long dispatchId);

    /** 待质检：已报工且未质检，且合格 + 不良大于 0 */
    @Select("""
            SELECT r.id           AS reportId,
                   r.report_no    AS reportNo,
                   o.order_no     AS orderNo,
                   w.work_order_no AS workOrderNo,
                   p.process_name AS processName,
                   e.equip_code   AS equipCode,
                   r.good_qty     AS goodQty,
                   r.defect_qty   AS defectQty,
                   r.scrap_qty    AS scrapQty,
                   r.reporter,
                   r.report_time  AS reportTime
            FROM t_work_report r
                     JOIN t_dispatch d ON d.id = r.dispatch_id
                     JOIN t_work_order w ON w.id = d.work_order_id
                     LEFT JOIN t_order o ON o.id = w.order_id
                     JOIN t_process p ON p.id = d.process_id
                     JOIN t_equipment e ON e.id = d.equip_id
            WHERE r.checked = 0 AND (r.good_qty + r.defect_qty) > 0
            ORDER BY r.report_time DESC
            """)
    List<PendingCheckVO> selectPendingCheck();

    /** 薪资汇总：只按合格数量乘工价，按员工分组 */
    @Select("""
            SELECT d.employee_no                        AS employeeNo,
                   MAX(s.employee_name)                 AS employeeName,
                   SUM(r.good_qty)                      AS goodQty,
                   SUM(r.defect_qty)                    AS defectQty,
                   SUM(r.scrap_qty)                     AS scrapQty,
                   SUM(r.good_qty * IFNULL(pr.unit_price, 0)) AS amount
            FROM t_work_report r
                     JOIN t_dispatch d ON d.id = r.dispatch_id
                     JOIN t_process p ON p.id = d.process_id
                     LEFT JOIN t_piece_rate pr ON pr.process_code = p.process_code
                     LEFT JOIN t_employee_skill s ON s.employee_no = d.employee_no
            WHERE d.employee_no IS NOT NULL AND d.employee_no <> ''
            GROUP BY d.employee_no
            ORDER BY amount DESC
            """)
    List<PayrollRowVO> selectPayroll();
}
