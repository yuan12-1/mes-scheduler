package com.mes.scheduler.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 报工单。必须对应派工单，且 合格 + 不良 + 报废 不得超过派工数量。
 */
@Data
@TableName("t_work_report")
public class WorkReport {

    @TableId(type = IdType.AUTO)
    private Long id;

    private String reportNo;

    private Long dispatchId;

    private Integer goodQty;

    private Integer defectQty;

    private Integer scrapQty;

    /** 本批报工工时（小时） */
    private java.math.BigDecimal workHours;

    /** 班次：DAY 白班 / NIGHT 晚班，按报工时刻落在哪个班次 */
    private String shiftCode;

    /** 异常标记：1 异常 / 0 正常 */
    private Integer exceptionFlag;

    /** 异常说明 */
    private String exceptionNote;

    /** 报工时的工序工价快照（元/件），改价不影响已提交报工 */
    private java.math.BigDecimal unitPrice;

    /** 报工时的计件金额快照 = good_qty × unit_price */
    private java.math.BigDecimal amount;

    private String reporter;

    private LocalDateTime reportTime;

    /** 0 未质检 / 1 已质检 */
    private Integer checked;
}
