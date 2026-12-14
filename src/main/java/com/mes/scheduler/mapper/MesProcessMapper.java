package com.mes.scheduler.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.mes.scheduler.entity.MesProcess;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

@Mapper
public interface MesProcessMapper extends BaseMapper<MesProcess> {

    /** 按工单批量取工序，一次往返取回整批工艺路线 */
    @Select("<script>SELECT * FROM t_process WHERE work_order_id IN "
            + "<foreach collection='ids' item='id' open='(' separator=',' close=')'>#{id}</foreach> "
            + "ORDER BY work_order_id, seq_no</script>")
    List<MesProcess> selectByWorkOrderIds(@Param("ids") List<Long> ids);
}
