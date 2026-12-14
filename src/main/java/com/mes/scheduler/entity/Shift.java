package com.mes.scheduler.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalTime;

/**
 * 班次模板表。对应 t_shift。
 * 排产的可用时窗由班次展开：白班 08:00-17:00，晚班 17:00-次日 01:00。
 * crossDay=1 表示结束时间落在次日。
 */
@Data
@TableName("t_shift")
public class Shift {

    @TableId(type = IdType.AUTO)
    private Long id;

    /** 车间编码，ALL 表示全车间通用 */
    private String workshopCode;

    private String shiftCode;

    /** 1 白班 / 2 晚班 */
    private Integer shiftType;

    private LocalTime startTime;

    private LocalTime endTime;

    /** 有效工时（小时），已扣除休息 */
    private BigDecimal effectiveHours;

    private BigDecimal maxDailyHours;

    /** 1 表示跨日 */
    private Integer crossDay;
}
