package com.mes.scheduler.vo;

import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 任务列表视图：一次返回任务本身与最新一份结果的统计，
 * 供前端历史任务下拉与结果卡片使用，避免逐条再查结果表。
 */
@Data
public class TaskSummaryVO {

    private Long taskId;

    private String taskNo;

    private String strategyType;

    /** 0 待执行 / 1 执行中 / 2 完成 / 3 失败 */
    private Integer status;

    private LocalDateTime createTime;

    /** 工单范围数量，取自 scope_json 的长度 */
    private Integer orderCount;

    private BigDecimal makespanHours;

    private BigDecimal avgUtilization;

    private Integer onTimeCount;

    private Integer delayedCount;

    private Integer setupCount;

    private Integer conflictCount;

    /** 明细条数，未执行时为 0 */
    private Integer itemCount;
}
