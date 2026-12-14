package com.mes.scheduler.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.mes.scheduler.entity.Dispatch;
import com.mes.scheduler.vo.DispatchVO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

@Mapper
public interface DispatchMapper extends BaseMapper<Dispatch> {

    /** 按任务列出派工单，带回已报工数量，供看板与报工选择 */
    @Select("""
            SELECT d.id,
                   d.dispatch_no  AS dispatchNo,
                   o.order_no     AS orderNo,
                   w.work_order_no AS workOrderNo,
                   p.seq_no       AS processSeq,
                   p.process_name AS processName,
                   e.equip_code   AS equipCode,
                   d.employee_no  AS employeeNo,
                   d.plan_start   AS planStart,
                   d.plan_end     AS planEnd,
                   d.qty,
                   IFNULL(SUM(r.good_qty + r.defect_qty + r.scrap_qty), 0) AS reportedQty,
                   d.status,
                   d.task_id      AS taskId
            FROM t_dispatch d
                     LEFT JOIN t_work_report r ON r.dispatch_id = d.id
                     LEFT JOIN t_work_order w ON w.id = d.work_order_id
                     LEFT JOIN t_order o ON o.id = w.order_id
                     LEFT JOIN t_process p ON p.id = d.process_id
                     LEFT JOIN t_equipment e ON e.id = d.equip_id
            WHERE (#{taskId} IS NULL OR d.task_id = #{taskId})
            GROUP BY d.id
            ORDER BY d.plan_start, d.id
            """)
    List<DispatchVO> selectByTask(@Param("taskId") Long taskId);

    /** 按工单查派工单，用于全链路追溯 */
    @Select("""
            SELECT d.id,
                   d.dispatch_no  AS dispatchNo,
                   o.order_no     AS orderNo,
                   w.work_order_no AS workOrderNo,
                   p.seq_no       AS processSeq,
                   p.process_name AS processName,
                   e.equip_code   AS equipCode,
                   d.employee_no  AS employeeNo,
                   d.plan_start   AS planStart,
                   d.plan_end     AS planEnd,
                   d.qty,
                   IFNULL(SUM(r.good_qty + r.defect_qty + r.scrap_qty), 0) AS reportedQty,
                   d.status,
                   d.task_id      AS taskId
            FROM t_dispatch d
                     LEFT JOIN t_work_report r ON r.dispatch_id = d.id
                     LEFT JOIN t_work_order w ON w.id = d.work_order_id
                     LEFT JOIN t_order o ON o.id = w.order_id
                     LEFT JOIN t_process p ON p.id = d.process_id
                     LEFT JOIN t_equipment e ON e.id = d.equip_id
            WHERE d.work_order_id = #{workOrderId}
            GROUP BY d.id
            ORDER BY d.plan_start, d.id
            """)
    List<DispatchVO> selectByWorkOrder(@Param("workOrderId") Long workOrderId);
}
