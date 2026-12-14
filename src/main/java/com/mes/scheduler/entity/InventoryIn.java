package com.mes.scheduler.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 成品入库单。入库数量必须等于质检合格数量，并由入库动作回写订单完工进度。
 */
@Data
@TableName("t_inventory_in")
public class InventoryIn {

    @TableId(type = IdType.AUTO)
    private Long id;

    private String inNo;

    private Long checkId;

    private String itemType;

    private Integer qty;

    private String warehouse;

    private LocalDateTime inTime;
}
