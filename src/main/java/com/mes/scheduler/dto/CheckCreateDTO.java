package com.mes.scheduler.dto;

import jakarta.validation.constraints.NotNull;
import lombok.Data;

/** 质检请求：全检口径，合格 + 不合格 必须等于送检数。 */
@Data
public class CheckCreateDTO {

    @NotNull(message = "报工单不能为空")
    private Long reportId;

    @NotNull(message = "合格数不能为空")
    private Integer passQty;

    @NotNull(message = "不合格数不能为空")
    private Integer failQty;

    private String defectReason;

    private String checker = "QC01";
}
