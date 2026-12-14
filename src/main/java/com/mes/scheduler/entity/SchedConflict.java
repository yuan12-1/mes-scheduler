package com.mes.scheduler.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

/** 排产冲突说明：被整单阻断的工序，不混进计划明细。 */
@Data
@TableName("t_sched_conflict")
public class SchedConflict {
    @TableId(type = IdType.AUTO)
    private Long id;
    private Long resultId;
    private Long workOrderId;
    private Long processId;
    private String conflictDesc;
}
