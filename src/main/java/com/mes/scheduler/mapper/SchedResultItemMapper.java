package com.mes.scheduler.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.mes.scheduler.entity.SchedResultItem;
import com.mes.scheduler.vo.SchedResultItemVO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

@Mapper
public interface SchedResultItemMapper extends BaseMapper<SchedResultItem> {

    /**
     * 按结果主表 ID 查询工序计划明细，联表取工单号、工序名与设备编号。
     * 一条 SQL 取回甘特图需要的全部字段，避免逐条查询造成 N+1。
     */
    List<SchedResultItemVO> selectItemsByResultId(@Param("resultId") Long resultId);
}
