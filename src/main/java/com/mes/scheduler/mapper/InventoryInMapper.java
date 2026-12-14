package com.mes.scheduler.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.mes.scheduler.entity.InventoryIn;
import com.mes.scheduler.vo.InboundRecordVO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Select;

import java.util.List;

@Mapper
public interface InventoryInMapper extends BaseMapper<InventoryIn> {

    /** 已入库记录：联表取订单、工单、工序与质检单号 */
    @Select("""
            SELECT i.in_no        AS inNo,
                   q.check_no     AS checkNo,
                   o.order_no     AS orderNo,
                   w.work_order_no AS workOrderNo,
                   p.process_name AS processName,
                   i.qty,
                   i.warehouse,
                   i.in_time      AS inTime
            FROM t_inventory_in i
                     JOIN t_quality_check q ON q.id = i.check_id
                     JOIN t_work_report r ON r.id = q.report_id
                     JOIN t_dispatch d ON d.id = r.dispatch_id
                     JOIN t_work_order w ON w.id = d.work_order_id
                     LEFT JOIN t_order o ON o.id = w.order_id
                     JOIN t_process p ON p.id = d.process_id
            ORDER BY i.in_time DESC, i.id DESC
            LIMIT 50
            """)
    List<InboundRecordVO> selectInboundRecords();
}
