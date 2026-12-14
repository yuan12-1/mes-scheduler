package com.mes.scheduler.service;

import com.mes.scheduler.dto.SchedTaskCreateDTO;
import com.mes.scheduler.entity.SchedTask;
import com.mes.scheduler.entity.WorkOrder;
import com.mes.scheduler.vo.SchedExecuteVO;
import com.mes.scheduler.vo.SchedResultItemVO;
import com.mes.scheduler.vo.SchedTaskCreateVO;
import com.mes.scheduler.vo.TaskSummaryVO;

import java.util.List;

/**
 * 排产任务服务。只做编排，不执行排产算法——算法由实验三的 Strategy 实现类承担。
 */
public interface SchedulingService {

    /**
     * 创建排产任务：校验工单、落任务与参数、返回可排与挂起结果。
     */
    SchedTaskCreateVO createTask(SchedTaskCreateDTO dto);

    /**
     * 执行排产：装配输入、调用策略、落结果与明细、更新任务状态。
     */
    SchedExecuteVO executeTask(Long taskId);

    /** 可排工单列表，供前端表单选择 */
    List<WorkOrder> listWorkOrders();

    /**
     * 按任务查询工序计划明细，供甘特图展示。
     */
    List<SchedResultItemVO> listItems(Long taskId);

    /** 明细查询：可按工单、设备、日期（yyyy-MM-dd）过滤，参数为空表示不过滤 */
    List<SchedResultItemVO> listItems(Long taskId, String workOrderNo, String equipCode, String date);

    /** 冲突说明：被整单阻断的工单与工序 */
    List<java.util.Map<String, Object>> listConflicts(Long taskId);

    /** 设备列表，供设备管理页与排产筛选使用 */
    List<com.mes.scheduler.entity.Equipment> listEquipments();

    /** 切换设备状态：0 可用 / 1 维护中 / 2 停用 */
    void updateEquipmentStatus(Long id, Integer status);

    /** 任务列表与最新结果统计，供历史任务下拉 */
    List<TaskSummaryVO> listTaskSummaries();
}
