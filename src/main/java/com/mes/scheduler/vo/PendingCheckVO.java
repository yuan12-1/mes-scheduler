package com.mes.scheduler.vo;

import lombok.Data;

import java.time.LocalDateTime;

/** 待质检列表：已报工但尚未开质检单的记录。 */
@Data
public class PendingCheckVO {

    private Long reportId;

    private String reportNo;

    private String orderNo;

    private String workOrderNo;

    private String processName;

    private String equipCode;

    private Integer goodQty;

    private Integer defectQty;

    private Integer scrapQty;

    private String reporter;

    private LocalDateTime reportTime;
}
