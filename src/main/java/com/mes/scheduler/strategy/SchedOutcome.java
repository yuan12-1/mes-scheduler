package com.mes.scheduler.strategy;

import lombok.Data;

import java.math.BigDecimal;
import java.util.List;

/**
 * 策略输出：计划明细 + 统计指标。
 * 指标在同一次遍历中算出，避免二次扫描。
 */
@Data
public class SchedOutcome {

    private List<PlanItem> items;

    /** 总工期（小时）：最晚完工与排产起点之差 */
    private BigDecimal makespanHours;

    /** 平均设备利用率：有效加工工时 ÷（设备台数 × 总工期） */
    private BigDecimal avgUtilization;

    /** 按期工单数 / 延期工单数 */
    private Integer onTimeCount;

    private Integer delayedCount;

    /** 换型次数（发生设备换色的次数） */
    private Integer setupCount;

    /** 冲突条数：被降级或挂起的工序数 */
    private Integer conflictCount;

    /** 冲突说明：被整单阻断的工序及原因 */
    private List<PlanItem> conflicts;
}
