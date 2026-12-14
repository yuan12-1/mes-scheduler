package com.mes.scheduler.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 派工单。只能由排产明细生成：result_item_id 唯一，一明细一派工，
 * 数量取工单数量，设备与计划时间直接继承明细。
 */
@Data
@TableName("t_dispatch")
public class Dispatch {

    @TableId(type = IdType.AUTO)
    private Long id;

    private String dispatchNo;

    private Long taskId;

    private Long resultItemId;

    private Long workOrderId;

    private Long processId;

    private Long equipId;

    private String employeeNo;

    private LocalDateTime planStart;

    private LocalDateTime planEnd;

    private Integer qty;

    /** 0 待报工 / 1 部分报工 / 2 已完工 */
    private Integer status;

    private LocalDateTime createTime;
}
