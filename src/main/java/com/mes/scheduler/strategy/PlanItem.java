package com.mes.scheduler.strategy;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * 一条工序计划明细。策略层只产出这个结构，落库由 Service 负责。
 * sortKey 与 ruleApplied 是可解释性的依据：任何一条明细都能回答
 * “为什么排在这台设备、这个时间”。
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class PlanItem {

    private Long workOrderId;

    private Long processId;

    private Long equipId;

    private String employeeNo;

    private LocalDateTime planStart;

    private LocalDateTime planEnd;

    /** 排序键，形如 P1|2026-11-25|CR0.87 */
    private String sortKey;

    /** 命中的规则：EDD / CR / 同色连续 */
    private String ruleApplied;

    /** 冲突或降级原因，正常为 null */
    private String conflictDesc;
}
