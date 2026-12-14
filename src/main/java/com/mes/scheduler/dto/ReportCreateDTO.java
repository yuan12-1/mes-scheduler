package com.mes.scheduler.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

/** 报工请求：合格 + 不良 + 报废 不得超过派工数量。 */
@Data
public class ReportCreateDTO {

    @NotNull(message = "派工单不能为空")
    private Long dispatchId;

    @Min(value = 0, message = "合格数不能为负")
    private Integer goodQty = 0;

    @Min(value = 0, message = "不良数不能为负")
    private Integer defectQty = 0;

    @Min(value = 0, message = "报废数不能为负")
    private Integer scrapQty = 0;

    @jakarta.validation.constraints.DecimalMin(value = "0.1", message = "报工工时必须大于 0")
    @jakarta.validation.constraints.DecimalMax(value = "24", message = "单次报工工时不能超过 24 小时")
    private java.math.BigDecimal workHours;

    /** 0 正常 / 1 异常 */
    private Integer exceptionFlag = 0;

    private String exceptionNote;

    private String reporter = "E001";
}
