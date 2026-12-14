package com.mes.scheduler.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 质检单。全检口径：送检数 = 报工合格数 + 报工不良数，合格数 + 不合格数 = 送检数。
 */
@Data
@TableName("t_quality_check")
public class QualityCheck {

    @TableId(type = IdType.AUTO)
    private Long id;

    private String checkNo;

    private Long reportId;

    private Integer checkQty;

    private Integer passQty;

    private Integer failQty;

    private String defectReason;

    private String checker;

    private LocalDateTime checkTime;
}
