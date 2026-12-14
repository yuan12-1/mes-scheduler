package com.mes.scheduler.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.mes.scheduler.entity.QualityCheck;
import com.mes.scheduler.vo.CheckedVO;
import com.mes.scheduler.vo.PendingInboundVO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Select;

import java.util.List;

@Mapper
public interface QualityCheckMapper extends BaseMapper<QualityCheck> {

    /** 待入库：有合格数量且尚未生成入库单 */
    @Select("""
            SELECT q.id          AS checkId,
                   q.check_no    AS checkNo,
                   o.order_no    AS orderNo,
                   w.work_order_no AS workOrderNo,
                   p.process_name AS processName,
                   q.check_qty   AS checkQty,
                   q.pass_qty    AS passQty,
                   q.fail_qty    AS failQty,
                   q.checker,
                   q.check_time  AS checkTime
            FROM t_quality_check q
                     JOIN t_work_report r ON r.id = q.report_id
                     JOIN t_dispatch d ON d.id = r.dispatch_id
                     JOIN t_work_order w ON w.id = d.work_order_id
                     LEFT JOIN t_order o ON o.id = w.order_id
                     JOIN t_process p ON p.id = d.process_id
            WHERE q.pass_qty > 0
              AND NOT EXISTS (SELECT 1 FROM t_inventory_in i WHERE i.check_id = q.id)
            ORDER BY q.check_time DESC
            """)
    List<PendingInboundVO> selectPendingInbound();

    /** 已质检记录，按时间倒序，带回是否已入库 */
    @Select("""
            SELECT q.id          AS checkId,
                   q.check_no    AS checkNo,
                   o.order_no    AS orderNo,
                   w.work_order_no AS workOrderNo,
                   p.process_name AS processName,
                   q.check_qty   AS checkQty,
                   q.pass_qty    AS passQty,
                   q.fail_qty    AS failQty,
                   q.checker,
                   q.check_time  AS checkTime,
                   IF(i.id IS NULL, 0, 1) AS inbound
            FROM t_quality_check q
                     JOIN t_work_report r ON r.id = q.report_id
                     JOIN t_dispatch d ON d.id = r.dispatch_id
                     JOIN t_work_order w ON w.id = d.work_order_id
                     LEFT JOIN t_order o ON o.id = w.order_id
                     JOIN t_process p ON p.id = d.process_id
                     LEFT JOIN t_inventory_in i ON i.check_id = q.id
            ORDER BY q.check_time DESC, q.id DESC
            LIMIT 50
            """)
    List<CheckedVO> selectChecked();
}
