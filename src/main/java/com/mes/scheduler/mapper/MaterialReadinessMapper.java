package com.mes.scheduler.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.mes.scheduler.entity.MaterialReadiness;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

@Mapper
public interface MaterialReadinessMapper extends BaseMapper<MaterialReadiness> {

    /** 取每张工单最新一次齐套快照 */
    @Select("<script>SELECT r.* FROM t_material_readiness r "
            + "JOIN (SELECT work_order_id, MAX(check_time) mt FROM t_material_readiness "
            + "WHERE work_order_id IN "
            + "<foreach collection='ids' item='id' open='(' separator=',' close=')'>#{id}</foreach>"
            + " GROUP BY work_order_id) t "
            + "ON t.work_order_id = r.work_order_id AND t.mt = r.check_time</script>")
    List<MaterialReadiness> selectLatestByOrderIds(@Param("ids") List<Long> orderIds);
}
