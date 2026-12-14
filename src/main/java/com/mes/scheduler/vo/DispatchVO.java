package com.mes.scheduler.vo;

import lombok.Data;

import java.time.LocalDateTime;

/** 派工单视图：联表带回订单号、工单号、工序、设备与已报工数量。 */
@Data
public class DispatchVO {

    private Long id;

    private String dispatchNo;

    private String orderNo;

    private String workOrderNo;

    private Integer processSeq;

    private String processName;

    private String equipCode;

    private String employeeNo;

    private LocalDateTime planStart;

    private LocalDateTime planEnd;

    private Integer qty;

    private Integer reportedQty;

    /** 0 待报工 / 1 部分报工 / 2 已完工 */
    private Integer status;

    private Long taskId;
}
