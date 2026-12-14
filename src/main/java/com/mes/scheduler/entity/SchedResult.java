package com.mes.scheduler.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 排产结果主表。对应 t_sched_result。
 * 保存一次排产的统计指标与参数快照，保证结果可复现。
 */
@Data
@TableName("t_sched_result")
public class SchedResult {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long taskId;

    private BigDecimal makespanHours;

    private BigDecimal avgUtilization;

    private Integer onTimeCount;

    private Integer delayedCount;

    private Integer setupCount;

    private Integer conflictCount;

    /** 参数快照，与明细同版本，用于重放与复盘 */
    private String paramSnapshot;

    /** 0 草稿 / 1 已发布 / 2 失效 */
    private Integer publishStatus;

    private LocalDateTime createTime;
}
