package com.mes.scheduler.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

/**
 * 人员技能表。对应 t_employee_skill。
 * 关键工序（如车缝）要求持证上岗，派工时按 skill_code 找在岗人员。
 */
@Data
@TableName("t_employee_skill")
public class EmployeeSkill {

    @TableId(type = IdType.AUTO)
    private Long id;

    private String employeeNo;

    private String employeeName;

    private String skillCode;

    /** 技能等级 1~5 */
    private Integer skillLevel;

    private String workshopCode;

    /** 1 表示在岗可派 */
    private Integer availableFlag;
}
