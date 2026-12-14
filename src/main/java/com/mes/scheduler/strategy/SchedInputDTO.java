package com.mes.scheduler.strategy;

import com.mes.scheduler.dto.SchedTaskCreateDTO;
import com.mes.scheduler.entity.EmployeeSkill;
import com.mes.scheduler.entity.Equipment;
import com.mes.scheduler.entity.MesProcess;
import com.mes.scheduler.entity.Shift;
import com.mes.scheduler.entity.WorkOrder;
import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 策略输入。由 Service 装配完成后一次性交给策略实现，
 * 策略内部不再访问数据库，保证同一份输入重放得到同一份结果。
 */
@Data
public class SchedInputDTO {

    /** 待排工单，已通过状态与齐套校验 */
    private List<WorkOrder> orders;

    /** 这批工单的全部工序，按工单与序号排序 */
    private List<MesProcess> processes;

    /** 可用设备（status=0） */
    private List<Equipment> equipments;

    /** 班次模板 */
    private List<Shift> shifts;

    /** 在岗人员技能 */
    private List<EmployeeSkill> employees;

    /** 策略参数：权重、CR 阈值、粒度、换型时间 */
    private SchedTaskCreateDTO.Param params;

    /** 排产起点：取任务的冻结边界，为空时取当前时间 */
    private LocalDateTime planStart;
}
