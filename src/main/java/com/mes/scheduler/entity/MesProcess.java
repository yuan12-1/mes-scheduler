package com.mes.scheduler.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;

/**
 * 工序表。对应 t_process。
 * 工艺路线的载体：序号决定先后，标准工时决定占用时长，
 * 设备类型与技能要求是派工时筛候选资源的条件。
 * 类名用 MesProcess 以避免与 java.lang.Process 冲突。
 */
@Data
@TableName("t_process")
public class MesProcess {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long workOrderId;

    /** 工序序号，1 开始，沿工艺路线递增 */
    private Integer seqNo;

    private String processCode;

    private String processName;

    /** 标准工时（小时），按工单批量折算后的值 */
    private BigDecimal stdHours;

    /** 所需设备类型：裁断机 / 高车 / 组装线 / 包装台 */
    private String equipType;

    /** 所需设备规格，空表示不限 */
    private String equipSpec;

    private String workshopCode;

    /** 所需技能编码，空表示无持证要求 */
    private String skillRequired;

    /** 转序时间（分钟），前道完工到本道可开工的间隔 */
    private Integer transferMinutes;

    /** 前道工序 ID，首道为 null */
    private Long preProcessId;
}
