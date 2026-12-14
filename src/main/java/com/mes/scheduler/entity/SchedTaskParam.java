package com.mes.scheduler.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

/**
 * 排产策略参数表。对应 t_sched_task_param。
 * 键值结构：标量参数进 paramValue，嵌套结构（如软约束权重）进 paramJson。
 */
@Data
@TableName("t_sched_task_param")
public class SchedTaskParam {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long taskId;

    /** 参数键：crThreshold / timeGranularityMin / softWeights */
    private String paramKey;

    /** 标量参数值 */
    private String paramValue;

    /** 结构化参数值，如软约束权重 */
    private String paramJson;
}
