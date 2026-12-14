package com.mes.scheduler.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 排产任务表。对应 t_sched_task。
 * 记录“这一次按什么规则排”：策略类型、工单范围、冻结边界与版本。
 */
@Data
@TableName("t_sched_task")
public class SchedTask {

    @TableId(type = IdType.AUTO)
    private Long id;

    /** 任务号，形如 ST-20261121-001 */
    private String taskNo;

    /** 策略类型：RULE_HEURISTIC */
    private String strategyType;

    /** 工单范围 JSON 数组 */
    private String scopeJson;

    /** 冻结边界：早于该时间的已开工工序不参与重排 */
    private LocalDateTime lockBaseTime;

    /** 0 待执行 / 1 执行中 / 2 完成 / 3 失败 */
    private Integer status;

    /** 重排版本号，每次重排 +1 */
    private Integer version;

    private String createBy;

    private LocalDateTime createTime;
}
