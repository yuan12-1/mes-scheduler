package com.mes.scheduler.strategy;

/**
 * 排产策略接口。实验三新增的全部算法都实现它，
 * 调用方（SchedulingServiceImpl）只依赖这个接口，
 * 换策略只换一个枚举值，不改任何调用代码。
 */
public interface SchedulingStrategy {

    /** 策略类型标识，与 t_sched_task.strategy_type 对应 */
    String type();

    /** 执行排产，返回明细与统计指标 */
    SchedOutcome schedule(SchedInputDTO input);
}
