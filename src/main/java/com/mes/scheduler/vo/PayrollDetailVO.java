package com.mes.scheduler.vo;

import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/** 薪资明细：一条报工对应的计件结果（只做计件）。 */
@Data
public class PayrollDetailVO {
    private String reportNo;
    private String employeeNo;
    private String employeeName;
    private String workOrderNo;
    private String processName;
    private Integer goodQty;
    private BigDecimal workHours;
    private String shiftCode;
    private LocalDateTime reportTime;
    private BigDecimal unitPrice;
    private BigDecimal amount;
}
