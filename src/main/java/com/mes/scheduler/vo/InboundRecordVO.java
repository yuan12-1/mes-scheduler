package com.mes.scheduler.vo;

import lombok.Data;

import java.time.LocalDateTime;

/** 已入库记录：从成品入库单反查订单、工单与工序。 */
@Data
public class InboundRecordVO {

    private String inNo;

    private String checkNo;

    private String orderNo;

    private String workOrderNo;

    private String processName;

    private Integer qty;

    private String warehouse;

    private LocalDateTime inTime;
}
