package com.mes.scheduler.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * 客户订单。链路起点：订单号是贯穿工单、派工、报工、质检、入库、薪资的主键。
 */
@Data
@TableName("t_order")
public class MesOrder {

    @TableId(type = IdType.AUTO)
    private Long id;

    private String orderNo;

    private String customerCode;

    private LocalDate orderDate;

    private Integer totalQty;

    /** 已入库数量，由入库动作累加回写 */
    private Integer deliveredQty;

    /** 0 进行中 / 1 已完成 */
    private Integer status;

    private LocalDateTime createTime;
}
