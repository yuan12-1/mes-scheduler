package com.mes.scheduler.strategy;

import com.mes.scheduler.common.BizException;
import com.mes.scheduler.strategy.impl.EddPureStrategy;
import com.mes.scheduler.strategy.impl.RuleHeuristicStrategy;
import org.springframework.stereotype.Component;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 策略工厂。启动时把全部实现按 type 注册进 Map，
 * 调用方按 t_sched_task.strategy_type 取实例。
 * 新增一种策略只需实现接口并在这里注册一行，调用代码零改动。
 */
@Component
public class StrategyFactory {

    private final Map<String, SchedulingStrategy> registry = new HashMap<>();

    public StrategyFactory() {
        register(new RuleHeuristicStrategy());
        register(new EddPureStrategy());
    }

    private void register(SchedulingStrategy strategy) {
        registry.put(strategy.type(), strategy);
    }

    public SchedulingStrategy get(String type) {
        SchedulingStrategy strategy = registry.get(type);
        if (strategy == null) {
            throw BizException.paramInvalid("不支持的策略类型：" + type
                    + "，可选值 " + registry.keySet());
        }
        return strategy;
    }

    public List<String> types() {
        return List.copyOf(registry.keySet());
    }
}
