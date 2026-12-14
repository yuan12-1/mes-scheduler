package com.mes.scheduler.dto;

import jakarta.validation.constraints.NotNull;
import lombok.Data;

/** 入库请求：数量默认取质检合格数，不允许超过。 */
@Data
public class InboundCreateDTO {

    @NotNull(message = "质检单不能为空")
    private Long checkId;

    private Integer qty;

    private String warehouse = "成品仓";
}
