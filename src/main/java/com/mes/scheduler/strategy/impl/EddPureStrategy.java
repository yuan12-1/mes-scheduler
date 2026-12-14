package com.mes.scheduler.strategy.impl;

import com.mes.scheduler.entity.WorkOrder;
import com.mes.scheduler.strategy.SchedInputDTO;
import com.mes.scheduler.strategy.SchedulingStrategy;

import java.util.Comparator;

/**
 * 纯 EDD 策略（对照组）。
 * 只按交期升序派工，不做优先级加权、不做同色连续、设备按编码顺序先到先得。
 * 存在的意义是给混合策略提供一个“只改排序规则”的对照，
 * 两组的派工与约束代码完全相同，差异只来自排序与选机。
 */
public class EddPureStrategy extends RuleHeuristicStrategy {

    @Override
    public String type() {
        return "EDD_PURE";
    }

    @Override
    protected Comparator<WorkOrder> orderComparator(SchedInputDTO input) {
        return Comparator.comparing(WorkOrder::getDueDate);
    }

    /** 先到先得：按设备列表顺序取第一台排得下的，不做最早完工比较 */
    @Override
    protected Candidate choose(java.util.List<Candidate> candidates, WorkOrder order) {
        return candidates.get(0);
    }
}
