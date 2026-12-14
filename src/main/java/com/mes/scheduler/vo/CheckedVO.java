package com.mes.scheduler.vo;

import lombok.Data;

import java.time.LocalDateTime;

/** 已质检记录：带回是否已入库，方便判断下一步动作。 */
@Data
public class CheckedVO {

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

    /** 1 已入库 / 0 待入库 */
    private Integer inbound;
}
