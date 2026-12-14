package com.mes.scheduler.controller;

import com.mes.scheduler.common.R;
import com.mes.scheduler.dto.SchedTaskCreateDTO;
import com.mes.scheduler.entity.SchedTask;
import com.mes.scheduler.entity.Equipment;
import com.mes.scheduler.entity.WorkOrder;
import com.mes.scheduler.service.SchedulingService;
import com.mes.scheduler.vo.SchedExecuteVO;
import com.mes.scheduler.vo.SchedResultItemVO;
import com.mes.scheduler.vo.SchedTaskCreateVO;
import com.mes.scheduler.vo.TaskSummaryVO;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 排产接口层。只做三件事：接收参数、触发校验、把结果包进统一返回体。
 * 业务判断全部在 Service，异常由 GlobalExceptionHandler 统一转成 R。
 */
@Slf4j
@RestController
@RequestMapping("/api/sched")
@RequiredArgsConstructor
public class SchedulingController {

    private final SchedulingService schedulingService;

    /**
     * I01 创建排产任务。
     * @Valid 在进入方法体之前完成必填项与取值范围校验，不通过直接抛 MethodArgumentNotValidException。
     */
    @PostMapping("/task")
    public R<SchedTaskCreateVO> create(@Valid @RequestBody SchedTaskCreateDTO dto) {
        log.info("创建排产任务 taskName={} strategy={} 工单数={}",
                dto.getTaskName(), dto.getStrategyType(), dto.getOrderIds().size());
        return R.ok(schedulingService.createTask(dto));
    }

    /** 可排工单列表，供前端表单选择 */
    @GetMapping("/work-orders")
    public R<List<WorkOrder>> workOrders() {
        return R.ok(schedulingService.listWorkOrders());
    }

    /** 任务列表：带最新一份结果的统计，供前端历史下拉 */
    @GetMapping("/tasks")
    public R<List<TaskSummaryVO>> tasks() {
        return R.ok(schedulingService.listTaskSummaries());
    }

    /** I05 执行排产：按任务落库的策略类型求解，结果与明细落库 */
    @PostMapping("/task/{taskId}/execute")
    public R<SchedExecuteVO> execute(@PathVariable Long taskId) {
        log.info("执行排产任务 taskId={}", taskId);
        return R.ok(schedulingService.executeTask(taskId));
    }

    /** I04 查询任务下的工序计划明细，供甘特图渲染 */
    @GetMapping("/result/{taskId}/items")
    public R<List<SchedResultItemVO>> items(@PathVariable Long taskId,
                                            @RequestParam(required = false) String workOrderNo,
                                            @RequestParam(required = false) String equipCode,
                                            @RequestParam(required = false) String date) {
        log.info("查询工序明细 taskId={} 工单={} 设备={} 日期={}", taskId, workOrderNo, equipCode, date);
        return R.ok(schedulingService.listItems(taskId, workOrderNo, equipCode, date));
    }

    /** 排产冲突说明：被整单阻断的工单与工序 */
    @GetMapping("/result/{taskId}/conflicts")
    public R<List<java.util.Map<String, Object>>> conflicts(@PathVariable Long taskId) {
        return R.ok(schedulingService.listConflicts(taskId));
    }

    /** 设备列表：设备管理页与筛选下拉共用 */
    @GetMapping("/equipments")
    public R<List<Equipment>> equipments() {
        return R.ok(schedulingService.listEquipments());
    }

    /** 切换设备状态：0 可用 / 1 维护中 / 2 停用，排产只取可用设备 */
    @PostMapping("/equipment/{id}/status")
    public R<Void> updateEquipmentStatus(@PathVariable Long id, @RequestParam Integer status) {
        schedulingService.updateEquipmentStatus(id, status);
        return R.ok(null);
    }
}
