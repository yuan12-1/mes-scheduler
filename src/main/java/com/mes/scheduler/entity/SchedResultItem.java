package com.mes.scheduler.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 排产结果明细表。对应 t_sched_result_item。
 * 一条记录回答“哪张工单的哪道工序、在哪台设备、由谁、从几点做到几点”；
 * sortKey 与 ruleApplied 是结果可解释性的依据。
 */
@Data
@TableName("t_sched_result_item")
public class SchedResultItem {

    @TableId(type = IdType.AUTO)
    private Long id;

    /** 结果主表 ID */
    private Long resultId;

    private Long workOrderId;

    private Long processId;

    private Long equipId;

    /** 派工操作工号，来自人员技能表 */
    private String employeeNo;

    /** 计划开始，按 30 分钟粒度对齐 */
    private LocalDateTime planStart;

    private LocalDateTime planEnd;

    /** 排序键，形如 P1|2026-11-25|CR0.87 */
    private String sortKey;

    /** 命中的规则：EDD / CR / 同料同色 */
    private String ruleApplied;

    /** 冲突与降级原因，正常为 null */
    private String conflictDesc;
}
