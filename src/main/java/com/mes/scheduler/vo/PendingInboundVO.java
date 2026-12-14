package com.mes.scheduler.vo;

import lombok.Data;

import java.time.LocalDateTime;

/** 待入库列表：质检合格但尚未入库的批次。 */
@Data
public class PendingInboundVO {

    private Long checkId;

    private String checkNo;

    private String orderNo;

    private String workOrderNo;

    private String processName;

    private Integer checkQty;

    private Integer passQty;

    private Integer failQty;

    private String checker;

    private LocalDateTime checkTime;
}
