package com.mes.scheduler.vo;

import lombok.Data;

import java.time.LocalDateTime;

/**
 * 工序计划明细视图对象，用于甘特图展示。
 * 由 t_sched_result_item 联表 t_work_order、t_process、t_equipment 得到。
 */
@Data
public class SchedResultItemVO {

    private Long id;

    /** 工单号，来自 t_work_order */
    private String workOrderNo;

    /** 工序序号与名称，来自 t_process */
    private Integer seqNo;
    private String processName;

    /** 设备编号，来自 t_equipment */
    private String equipCode;

    private String employeeNo;

    private LocalDateTime planStart;

    private LocalDateTime planEnd;

    private String sortKey;

    private String ruleApplied;

    private String conflictDesc;
}
