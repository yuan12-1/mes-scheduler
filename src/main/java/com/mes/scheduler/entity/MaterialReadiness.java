package com.mes.scheduler.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 齐套快照表。对应 t_material_readiness。
 * 开工前置条件：关键件未齐则整单挂起，辅料缺料只挂风险标记。
 */
@Data
@TableName("t_material_readiness")
public class MaterialReadiness {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long workOrderId;

    private LocalDateTime checkTime;

    /** 齐套率 0~1 */
    private BigDecimal readyRate;

    /** 1 表示关键件已齐套 */
    private Integer keyItemReady;

    /** 缺料清单 JSON */
    private String shortageJson;
}
