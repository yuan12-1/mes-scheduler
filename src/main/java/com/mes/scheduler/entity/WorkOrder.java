package com.mes.scheduler.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 工单表。对应 t_work_order。
 * 排产对象与排序载体：优先级、交期、标准总工时是订单级排序的三个键值来源。
 */
@Data
@TableName("t_work_order")
public class WorkOrder {

    @TableId(type = IdType.AUTO)
    private Long id;

    /** 工单号，唯一 */
    /** 所属订单 */
    private Long orderId;

    /** 订单行号 */
    private Integer orderLine;

    private String workOrderNo;

    private String customerCode;

    /** 款号 */
    private String styleCode;

    /** 颜色编码，软约束“同色连续”的分组键 */
    private String colorCode;

    /** 面料编码，软约束“同料连续”的分组键 */
    private String fabricCode;

    private Integer qty;

    /** 优先级：1 急单 / 2 高 / 3 普通 */
    private Integer priorityLevel;

    /** 合同交期，EDD 排序键 */
    private LocalDateTime dueDate;

    /** 标准总工时，CR 计算的分母来源 */
    private BigDecimal stdTotalHours;

    /** 状态：1 已下达 / 2 生产中 / 3 完工 */
    private Integer orderStatus;

    /** 1 表示已开工锁定，重排时整单不动 */
    private Integer lockFlag;
}
