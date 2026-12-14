package com.mes.scheduler.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;

/**
 * 计件工价。工资只按合格报工数量 × 工价核算，返工与报废不计。
 */
@Data
@TableName("t_piece_rate")
public class PieceRate {

    @TableId(type = IdType.AUTO)
    private Long id;

    private String processCode;

    private String processName;

    private BigDecimal unitPrice;
}
