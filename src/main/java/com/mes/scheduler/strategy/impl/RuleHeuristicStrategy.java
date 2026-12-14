package com.mes.scheduler.strategy.impl;

import com.mes.scheduler.dto.SchedTaskCreateDTO;
import com.mes.scheduler.entity.Equipment;
import com.mes.scheduler.entity.MesProcess;
import com.mes.scheduler.entity.WorkOrder;
import com.mes.scheduler.strategy.ConstraintValidator;
import com.mes.scheduler.strategy.PlanItem;
import com.mes.scheduler.strategy.SchedInputDTO;
import com.mes.scheduler.strategy.SchedOutcome;
import com.mes.scheduler.strategy.SchedulingStrategy;
import com.mes.scheduler.strategy.ShiftWindow;
import lombok.extern.slf4j.Slf4j;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * 规则＋启发式混合策略（实验一推荐方案的落地实现）。
 * 第一层订单排序：优先级降序 → CR 小于阈值者优先 → 交期升序；
 * 第二层工序派工：沿工艺路线逐道找最早可行时窗，同色连续优先；
 * 第三层约束校验：能力匹配、时段不重叠、不跨班次，任一不通过则顺延。
 */
@Slf4j
public class RuleHeuristicStrategy implements SchedulingStrategy {

    protected final ConstraintValidator validator = new ConstraintValidator();

    @Override
    public String type() {
        return "RULE_HEURISTIC";
    }

    @Override
    public SchedOutcome schedule(SchedInputDTO input) {
        LocalDateTime planStart = input.getPlanStart();
        int granularity = input.getParams().getTimeGranularityMin();
        BigDecimal threshold = input.getParams().getCrThreshold();

        List<ShiftWindow> windows = ShiftWindow.expand(input.getShifts(), planStart, 30);
        Map<Long, List<MesProcess>> route = input.getProcesses().stream()
                .collect(Collectors.groupingBy(MesProcess::getWorkOrderId));
        Map<String, String> skillOwner = new HashMap<>();
        input.getEmployees().stream()
                .filter(e -> Integer.valueOf(1).equals(e.getAvailableFlag()))
                .forEach(e -> skillOwner.putIfAbsent(e.getSkillCode(), e.getEmployeeNo()));

        List<EquipState> states = input.getEquipments().stream()
                .map(EquipState::new).collect(Collectors.toList());

        List<WorkOrder> ordered = new ArrayList<>(input.getOrders());
        ordered.sort(orderComparator(input));

        List<PlanItem> items = new ArrayList<>();
        List<PlanItem> conflicts = new ArrayList<>();
        int setupCount = 0;
        int conflictCount = 0;

        for (WorkOrder order : ordered) {
            List<MesProcess> processes = route.getOrDefault(order.getId(), List.of());
            processes.sort(Comparator.comparing(MesProcess::getSeqNo));
            LocalDateTime prevEnd = planStart;

            for (MesProcess p : processes) {
                long durationMin = p.getStdHours().multiply(BigDecimal.valueOf(60)).longValue();
                LocalDateTime earliest = prevEnd.plusMinutes(
                        p.getTransferMinutes() == null ? 0 : p.getTransferMinutes());

                List<Candidate> candidates = new ArrayList<>();
                for (EquipState st : states) {
                    if (!canTake(st.equip, p)) {
                        continue;
                    }
                    int setup = setupMinutes(st.lastColor, order.getColorCode(), input.getParams());
                    for (ShiftWindow w : windows) {
                        LocalDateTime start = align(earliest.isAfter(w.getStart()) ? earliest : w.getStart(),
                                granularity);
                        LocalDateTime end = start.plusMinutes(setup + durationMin);
                        if (end.isAfter(w.getEnd())) {
                            continue;
                        }
                        String conflict = validator.check(st.equip, p, start, end, st.busy, windows);
                        if (conflict == null) {
                            candidates.add(new Candidate(st, start, end, setup));
                            break;
                        }
                    }
                }

                if (candidates.isEmpty()) {
                    // 前道工序排不进去时，整单后续工序都不能再排：
                    // 否则会出现“裁断停机、车缝照排”的假计划
                    conflictCount++;
                    String desc = "工单 " + order.getWorkOrderNo() + " 的「" + p.getProcessName()
                            + "」无可用时窗（设备停机或产能不足），整单阻断";
                    PlanItem conflict = new PlanItem();
                    conflict.setWorkOrderId(order.getId());
                    conflict.setProcessId(p.getId());
                    conflict.setSortKey(sortKey(order, planStart, threshold));
                    conflict.setRuleApplied("整单阻断");
                    conflict.setConflictDesc(desc);
                    conflicts.add(conflict);
                    log.warn("工序无可用时窗，整单阻断 工单={} 工序={}",
                            order.getWorkOrderNo(), p.getProcessName());
                    break;
                }

                Candidate chosen = choose(candidates, order);
                String prevColor = chosen.state.lastColor;
                chosen.state.busy.add(new LocalDateTime[]{chosen.start, chosen.end});
                chosen.state.lastColor = order.getColorCode();
                if (chosen.setup > 0) {
                    setupCount++;
                }

                PlanItem item = new PlanItem();
                item.setWorkOrderId(order.getId());
                item.setProcessId(p.getId());
                item.setEquipId(chosen.state.equip.getId());
                item.setEmployeeNo(p.getSkillRequired() == null ? null
                        : skillOwner.get(p.getSkillRequired()));
                item.setPlanStart(chosen.start);
                item.setPlanEnd(chosen.end);
                item.setSortKey(sortKey(order, planStart, threshold));
                item.setRuleApplied(ruleApplied(order, planStart, threshold, chosen, prevColor));
                items.add(item);
                prevEnd = chosen.end;
            }
        }

        return summarize(input, items, conflicts, setupCount, conflictCount);
    }

    /** 第一层：优先级 → CR → 交期。子类可整体替换排序规则 */
    protected Comparator<WorkOrder> orderComparator(SchedInputDTO input) {
        BigDecimal threshold = input.getParams().getCrThreshold();
        return (a, b) -> {
            int pa = a.getPriorityLevel() == null ? 3 : a.getPriorityLevel();
            int pb = b.getPriorityLevel() == null ? 3 : b.getPriorityLevel();
            if (pa != pb) {
                return Integer.compare(pa, pb);
            }
            BigDecimal cra = criticalRatio(a, input.getPlanStart());
            BigDecimal crb = criticalRatio(b, input.getPlanStart());
            boolean ua = cra.compareTo(threshold) < 0;
            boolean ub = crb.compareTo(threshold) < 0;
            if (ua != ub) {
                return ua ? -1 : 1;
            }
            if (ua && cra.compareTo(crb) != 0) {
                return cra.compareTo(crb);
            }
            return a.getDueDate().compareTo(b.getDueDate());
        };
    }

    /** 第二层：候选设备取最早完工，同色可省换型，天然形成连续排布 */
    protected Candidate choose(List<Candidate> candidates, WorkOrder order) {
        return candidates.stream()
                .min(Comparator.comparing((Candidate c) -> c.end)
                        .thenComparing(c -> c.state.lastColor != null
                                && c.state.lastColor.equals(order.getColorCode()) ? 0 : 1))
                .orElseThrow();
    }

    /** 换型时长：同色取 12 分钟，换色取 48 分钟，首次上机不计 */
    protected int setupMinutes(String lastColor, String color, SchedTaskCreateDTO.Param params) {
        if (lastColor == null) {
            return 0;
        }
        if (lastColor.equals(color)) {
            return params.getSetupSameColorMin() == null ? 12 : params.getSetupSameColorMin();
        }
        return params.getSetupChangeColorMin() == null ? 48 : params.getSetupChangeColorMin();
    }

    protected Candidate chooseFirst(List<Candidate> candidates) {
        return candidates.get(0);
    }

    protected boolean canTake(Equipment equip, MesProcess p) {
        return equip.getEquipType().equals(p.getEquipType())
                && equip.getWorkshopCode().equals(p.getWorkshopCode())
                && (p.getEquipSpec() == null || p.getEquipSpec().isBlank()
                || p.getEquipSpec().equals(equip.getEquipSpec()));
    }

    private LocalDateTime align(LocalDateTime t, int granularity) {
        LocalDateTime base = t.withSecond(0).withNano(0);
        int add = (granularity - base.getMinute() % granularity) % granularity;
        return base.plusMinutes(add);
    }

    private BigDecimal criticalRatio(WorkOrder order, LocalDateTime planStart) {
        double hours = Duration.between(planStart, order.getDueDate()).toMinutes() / 60.0;
        double std = order.getStdTotalHours() == null ? 1.0 : order.getStdTotalHours().doubleValue();
        return BigDecimal.valueOf(hours / std).setScale(2, RoundingMode.HALF_UP);
    }

    private String sortKey(WorkOrder o, LocalDateTime planStart, BigDecimal threshold) {
        return "P" + o.getPriorityLevel()
                + "|" + o.getDueDate().format(DateTimeFormatter.ofPattern("yyyy-MM-dd"))
                + "|CR" + criticalRatio(o, planStart);
    }

    private String ruleApplied(WorkOrder order, LocalDateTime planStart,
                               BigDecimal threshold, Candidate c, String prevColor) {
        BigDecimal cr = criticalRatio(order, planStart);
        String base = cr.compareTo(threshold) < 0 ? "CR" : "EDD";
        return c.setup > 0 && prevColor != null && prevColor.equals(order.getColorCode())
                ? base + "+同色连续" : base;
    }

    private SchedOutcome summarize(SchedInputDTO input, List<PlanItem> items,
                                   List<PlanItem> conflicts, int setupCount, int conflictCount) {
        LocalDateTime planStart = input.getPlanStart();
        SchedOutcome out = new SchedOutcome();
        out.setItems(items);
        out.setSetupCount(setupCount);
        out.setConflictCount(conflictCount);
        out.setConflicts(conflicts);

        LocalDateTime maxEnd = items.stream().map(PlanItem::getPlanEnd)
                .max(LocalDateTime::compareTo).orElse(planStart);
        double makespanH = items.isEmpty() ? 0.0
                : Math.max(Duration.between(planStart, maxEnd).toMinutes() / 60.0, 0.01);
        out.setMakespanHours(BigDecimal.valueOf(makespanH).setScale(2, RoundingMode.HALF_UP));

        // 利用率只算已排工序的工时；整单被阻断时工期与利用率都记 0，避免除零后溢出
        double util = 0.0;
        if (!items.isEmpty()) {
            Map<Long, Double> hours = input.getProcesses().stream().collect(Collectors.toMap(
                    MesProcess::getId, p -> p.getStdHours().doubleValue(), (a, b) -> a));
            double workH = items.stream().mapToDouble(i -> hours.getOrDefault(i.getProcessId(), 0.0)).sum();
            double capacityH = makespanH * input.getEquipments().size();
            util = capacityH <= 0 ? 0.0 : Math.min(workH / capacityH, 9.9999);
        }
        out.setAvgUtilization(BigDecimal.valueOf(util).setScale(4, RoundingMode.HALF_UP));

        int onTime = 0;
        int delayed = 0;
        Map<Long, LocalDateTime> orderEnd = new HashMap<>();
        for (PlanItem i : items) {
            orderEnd.merge(i.getWorkOrderId(), i.getPlanEnd(),
                    (a, b) -> a.isAfter(b) ? a : b);
        }
        for (WorkOrder o : input.getOrders()) {
            LocalDateTime end = orderEnd.get(o.getId());
            if (end != null && !end.isAfter(o.getDueDate())) {
                onTime++;
            } else {
                delayed++;
            }
        }
        out.setOnTimeCount(onTime);
        out.setDelayedCount(delayed);
        return out;
    }

    protected static class EquipState {
        final Equipment equip;
        final List<LocalDateTime[]> busy = new ArrayList<>();
        String lastColor;

        EquipState(Equipment equip) {
            this.equip = equip;
        }
    }

    protected static class Candidate {
        final EquipState state;
        final LocalDateTime start;
        final LocalDateTime end;
        final int setup;

        Candidate(EquipState state, LocalDateTime start, LocalDateTime end, int setup) {
            this.state = state;
            this.start = start;
            this.end = end;
            this.setup = setup;
        }
    }
}
