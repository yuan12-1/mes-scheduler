package com.mes.scheduler.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

/**
 * 设备表。对应 t_equipment。
 * 派工的候选资源：类型与规格决定能否承接某道工序，
 * 换型时间参与时窗计算，status=0 表示可用。
 */
@Data
@TableName("t_equipment")
public class Equipment {

    @TableId(type = IdType.AUTO)
    private Long id;

    private String equipCode;

    private String equipType;

    private String equipSpec;

    private String workshopCode;

    /** 每小时产能（件），用于批量折算与利用率参考 */
    private Integer capacityPerHour;

    /** 默认换型时间（分钟），可被策略参数覆盖 */
    private Integer setupMinutes;

    /** 1 表示瓶颈设备 */
    private Integer isBottleneck;

    /** 0 可用 / 1 维护中 / 2 停用 */
    private Integer status;
}
