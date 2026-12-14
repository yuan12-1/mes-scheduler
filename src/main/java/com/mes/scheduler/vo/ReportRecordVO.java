package com.mes.scheduler.vo;

import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/** 报工记录：报工查询与异常追溯用。 */
@Data
public class ReportRecordVO {
    private Long id;
    private String reportNo;
    private String orderNo;
    private String workOrderNo;
    private String processName;
    private String equipCode;
    private String employeeNo;
    private String employeeName;
    private Integer goodQty;
    private Integer defectQty;
    private Integer scrapQty;
    private BigDecimal workHours;
    private String reporter;
    private String shiftCode;
    private LocalDateTime reportTime;
    private Integer exceptionFlag;
    private String exceptionNote;
    private Integer checked;
    private BigDecimal unitPrice;
    private BigDecimal amount;
}
