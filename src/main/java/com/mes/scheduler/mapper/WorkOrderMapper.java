package com.mes.scheduler.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.mes.scheduler.entity.WorkOrder;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

@Mapper
public interface WorkOrderMapper extends BaseMapper<WorkOrder> {

    /** 按工单号批量查询，一次往返取回整个范围 */
    @Select("<script>SELECT * FROM t_work_order WHERE work_order_no IN "
            + "<foreach collection='nos' item='no' open='(' separator=',' close=')'>#{no}</foreach>"
            + "</script>")
    List<WorkOrder> selectByNos(@Param("nos") List<String> nos);

    /** 可排工单：已下达（status=1），按优先级、交期排序供前端勾选 */
    @Select("SELECT * FROM t_work_order WHERE order_status = 1 "
            + "ORDER BY priority_level, due_date")
    List<WorkOrder> selectSchedulable();
}
