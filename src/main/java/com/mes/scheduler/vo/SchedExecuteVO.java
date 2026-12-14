package com.mes.scheduler.vo;

import lombok.Data;

import java.math.BigDecimal;

/**
 * 排产执行结果视图。返回统计汇总而不是全部明细，
 * 明细由 /result/{taskId}/items 单独查询，避免一次返回上千行。
 */
@Data
public class SchedExecuteVO {

    private String taskNo;

    private String strategyType;

    private BigDecimal makespanHours;

    private BigDecimal avgUtilization;

    private Integer onTimeCount;

    private Integer delayedCount;

    private Integer setupCount;

    private Integer conflictCount;

    private Integer itemCount;

    private Long costMillis;
}
