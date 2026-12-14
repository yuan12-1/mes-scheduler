package com.mes.scheduler.strategy;

import com.mes.scheduler.entity.Equipment;
import com.mes.scheduler.entity.MesProcess;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 硬约束校验器。四类约束各一个方法，全部通过才允许落计划；
 * 任一条不通过就返回原因，由调用方决定“顺延 / 降级 / 挂起”。
 * 抽成独立类的目的是让约束可单测，也让主流程保持线性。
 */
public class ConstraintValidator {

    /**
     * 校验一个候选时段是否可用。
     *
     * @return null 表示通过；否则返回冲突原因
     */
    public String check(Equipment equip, MesProcess process,
                        LocalDateTime start, LocalDateTime end,
                        List<LocalDateTime[]> busy, List<ShiftWindow> windows) {
        // H4 设备能力匹配：类型必须一致，工序指定规格时规格也要一致
        if (!equip.getEquipType().equals(process.getEquipType())) {
            return "设备类型不匹配";
        }
        if (process.getEquipSpec() != null && !process.getEquipSpec().isBlank()
                && !process.getEquipSpec().equals(equip.getEquipSpec())) {
            return "设备规格不匹配";
        }
        // H5 同一设备时段不得重叠
        for (LocalDateTime[] span : busy) {
            if (start.isBefore(span[1]) && end.isAfter(span[0])) {
                return "设备时段重叠";
            }
        }
        // H7 必须完整落在同一个班次时窗内，不允许跨班次硬塞
        boolean inWindow = windows.stream()
                .anyMatch(w -> !start.isBefore(w.getStart()) && !end.isAfter(w.getEnd()));
        if (!inWindow) {
            return "跨越班次边界";
        }
        return null;
    }
}
