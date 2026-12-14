package com.mes.scheduler.strategy;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * 班次时窗。把 t_shift 的模板展开成带日期的 [start, end) 区间，
 * 跨日班次（晚班 17:00-次日 00:30）在这里就被处理掉，
 * 策略内部不再关心“跨不跨日”，只在这个区间里找空位。
 */
public class ShiftWindow {

    private final LocalDateTime start;

    private final LocalDateTime end;

    public ShiftWindow(LocalDateTime start, LocalDateTime end) {
        this.start = start;
        this.end = end;
    }

    public LocalDateTime getStart() {
        return start;
    }

    public LocalDateTime getEnd() {
        return end;
    }

    /** 从某天起展开 days 天的时窗，按开始时间升序 */
    public static List<ShiftWindow> expand(List<com.mes.scheduler.entity.Shift> shifts,
                                           LocalDateTime from, int days) {
        List<ShiftWindow> windows = new ArrayList<>();
        for (int d = 0; d < days; d++) {
            var day = from.toLocalDate().plusDays(d);
            for (var s : shifts) {
                LocalDateTime start = LocalDateTime.of(day, s.getStartTime());
                // 有效工时决定可用长度，晚班自然跨到次日
                LocalDateTime end = start.plusMinutes(
                        s.getEffectiveHours().multiply(java.math.BigDecimal.valueOf(60)).longValue());
                windows.add(new ShiftWindow(start, end));
            }
        }
        windows.sort((a, b) -> a.start.compareTo(b.start));
        return windows;
    }
}
