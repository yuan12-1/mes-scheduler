package com.mes.scheduler.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

/**
 * 排产任务创建请求。
 * 设计要点：传工单号数组而不是筛选条件、传完整参数而不是读默认值，
 * 保证同一份请求在任何时候重放都能得到同一批输入。
 */
@Data
public class SchedTaskCreateDTO {

    @NotBlank(message = "任务名不能为空")
    private String taskName;

    @NotBlank(message = "策略类型不能为空")
    private String strategyType;

    @NotEmpty(message = "至少选择一张工单")
    private List<String> orderIds;

    @Valid
    @NotNull(message = "策略参数不能为空")
    private Param params;

    /** 冻结边界，可空表示不锁定 */
    private LocalDateTime lockBaseTime;

    @NotBlank(message = "操作人不能为空")
    private String operator;

    @Data
    public static class Param {

        /** 优先级权重，默认 1.0 */
        @DecimalMin(value = "0.0", message = "优先级权重不能为负")
        private BigDecimal priorityWeight = BigDecimal.ONE;

        /** EDD 权重，默认 1.0 */
        @DecimalMin(value = "0.0", message = "EDD 权重不能为负")
        private BigDecimal eddWeight = BigDecimal.ONE;

        /** CR 阈值，低于该值提前插队 */
        @NotNull(message = "CR 阈值不能为空")
        @DecimalMin(value = "0.5", message = "CR 阈值应在 0.5～1.0 之间")
        @DecimalMax(value = "1.0", message = "CR 阈值应在 0.5～1.0 之间")
        private BigDecimal crThreshold;

        /** 时间粒度，只允许 30 或 60 分钟 */
        @NotNull(message = "时间粒度不能为空")
        private Integer timeGranularityMin;

        /** 同色换型分钟 */
        private Integer setupSameColorMin = 12;

        /** 换色换型分钟 */
        private Integer setupChangeColorMin = 48;

        /** 软约束权重，整体序列化进 param_json */
        private Map<String, BigDecimal> softWeights;
    }
}
