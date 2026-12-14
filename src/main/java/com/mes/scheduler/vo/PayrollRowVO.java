package com.mes.scheduler.vo;

import lombok.Data;

import java.math.BigDecimal;

/** 薪资汇总行：按员工汇总合格报工与计件金额。 */
@Data
public class PayrollRowVO {

    private String employeeNo;

    private String employeeName;

    private Integer goodQty;

    private Integer defectQty;

    private Integer scrapQty;

    private java.math.BigDecimal workHours;

    private BigDecimal amount;
}
