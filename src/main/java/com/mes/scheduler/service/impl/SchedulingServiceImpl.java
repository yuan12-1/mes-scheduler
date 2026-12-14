package com.mes.scheduler.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.mes.scheduler.common.BizException;
import com.mes.scheduler.dto.SchedTaskCreateDTO;
import com.mes.scheduler.entity.EmployeeSkill;
import com.mes.scheduler.entity.Equipment;
import com.mes.scheduler.entity.MaterialReadiness;
import com.mes.scheduler.entity.MesProcess;
import com.mes.scheduler.entity.SchedResult;
import com.mes.scheduler.entity.SchedResultItem;
import com.mes.scheduler.entity.SchedTask;
import com.mes.scheduler.entity.Shift;
import com.mes.scheduler.entity.SchedTaskParam;
import com.mes.scheduler.entity.WorkOrder;
import com.mes.scheduler.mapper.EmployeeSkillMapper;
import com.mes.scheduler.mapper.EquipmentMapper;
import com.mes.scheduler.mapper.MaterialReadinessMapper;
import com.mes.scheduler.mapper.MesProcessMapper;
import com.mes.scheduler.entity.SchedConflict;
import com.mes.scheduler.mapper.SchedConflictMapper;
import com.mes.scheduler.mapper.SchedResultItemMapper;
import com.mes.scheduler.mapper.SchedResultMapper;
import com.mes.scheduler.mapper.ShiftMapper;
import com.mes.scheduler.mapper.SchedTaskMapper;
import com.mes.scheduler.mapper.SchedTaskParamMapper;
import com.mes.scheduler.mapper.WorkOrderMapper;
import com.mes.scheduler.service.SchedulingService;
import com.mes.scheduler.strategy.PlanItem;
import com.mes.scheduler.strategy.SchedInputDTO;
import com.mes.scheduler.strategy.SchedOutcome;
import com.mes.scheduler.strategy.SchedulingStrategy;
import com.mes.scheduler.strategy.StrategyFactory;
import com.mes.scheduler.vo.SchedExecuteVO;
import com.mes.scheduler.vo.TaskSummaryVO;
import com.mes.scheduler.vo.SchedResultItemVO;
import com.mes.scheduler.vo.SchedTaskCreateVO;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;

/**
 * 排产任务编排层。事务边界在这里：任务主体与策略参数必须同生共死。
 * 算法不在这里——本实验只把输入装好，实验三用 Strategy 实现类替换 execute。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class SchedulingServiceImpl implements SchedulingService {

    /** 齐套率阈值，低于该值整单挂起；后续可外置到 t_sched_task_param */
    private static final BigDecimal READINESS_THRESHOLD = new BigDecimal("0.85");

    private final WorkOrderMapper workOrderMapper;
    private final SchedTaskMapper schedTaskMapper;
    private final SchedTaskParamMapper paramMapper;
    private final MaterialReadinessMapper readinessMapper;
    private final SchedResultMapper resultMapper;
    private final SchedResultItemMapper itemMapper;
    private final SchedConflictMapper conflictMapper;
    private final MesProcessMapper processMapper;
    private final EquipmentMapper equipmentMapper;
    private final ShiftMapper shiftMapper;
    private final EmployeeSkillMapper employeeSkillMapper;
    private final StrategyFactory strategyFactory;
    private final ObjectMapper objectMapper;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public SchedTaskCreateVO createTask(SchedTaskCreateDTO dto) {
        long begin = System.currentTimeMillis();

        // 0. 策略类型必须在工厂注册过，避免非法值落到执行阶段才暴露
        if (!strategyFactory.types().contains(dto.getStrategyType())) {
            throw BizException.paramInvalid("不支持的策略类型：" + dto.getStrategyType()
                    + "，可选值 " + strategyFactory.types());
        }

        // 0.1 时间粒度只允许 30 或 60 分钟（H9）
        Integer granularity = dto.getParams().getTimeGranularityMin();
        if (granularity == null || (granularity != 30 && granularity != 60)) {
            throw BizException.paramInvalid("时间粒度必须为 30 或 60 分钟，当前值 " + granularity);
        }

        // 1. 幂等：同策略 + 同范围 5 分钟内重复提交，直接拒绝并回带首次任务号
        String scopeJson = toJson(dto.getOrderIds());
        SchedTask duplicated = findDuplicated(dto, scopeJson);
        if (duplicated != null) {
            throw BizException.duplicated(duplicated.getTaskNo());
        }

        // 2. 工单存在性与状态校验（对应硬约束 H2）
        List<WorkOrder> orders = workOrderMapper.selectByNos(dto.getOrderIds());
        Map<String, WorkOrder> byNo = orders.stream()
                .collect(Collectors.toMap(WorkOrder::getWorkOrderNo, o -> o, (a, b) -> a));
        for (String no : dto.getOrderIds()) {
            WorkOrder wo = byNo.get(no);
            if (wo == null) {
                throw BizException.orderNotFound(no);
            }
            if (!Integer.valueOf(1).equals(wo.getOrderStatus())) {
                throw BizException.statusInvalid(no, wo.getOrderStatus());
            }
        }

        // 3. 冻结边界不得晚于最早交期，否则重排没有意义
        LocalDateTime earliestDue = orders.stream().map(WorkOrder::getDueDate)
                .filter(Objects::nonNull).min(LocalDateTime::compareTo).orElse(null);
        if (dto.getLockBaseTime() != null && earliestDue != null
                && dto.getLockBaseTime().isAfter(earliestDue)) {
            throw BizException.lockTimeInvalid();
        }

        // 4. 齐套校验（H3）：只挂起受影响的那张工单，不阻断整批
        List<SchedTaskCreateVO.SuspendedItem> suspended = checkReadiness(orders);

        // 5. 落任务主体
        SchedTask task = new SchedTask();
        task.setTaskNo(nextTaskNo());
        task.setStrategyType(dto.getStrategyType());
        task.setScopeJson(scopeJson);
        task.setLockBaseTime(dto.getLockBaseTime());
        task.setStatus(0);
        task.setVersion(1);
        task.setCreateBy(dto.getOperator());
        task.setCreateTime(LocalDateTime.now());
        schedTaskMapper.insert(task);

        // 6. 落策略参数：标量进 param_value，嵌套结构进 param_json
        saveParam(task.getId(), "crThreshold", dto.getParams().getCrThreshold().toPlainString(), null);
        saveParam(task.getId(), "timeGranularityMin", String.valueOf(dto.getParams().getTimeGranularityMin()), null);
        saveParam(task.getId(), "setupSameColorMin", String.valueOf(dto.getParams().getSetupSameColorMin()), null);
        saveParam(task.getId(), "setupChangeColorMin", String.valueOf(dto.getParams().getSetupChangeColorMin()), null);
        saveParam(task.getId(), "softWeights", null, toJson(dto.getParams().getSoftWeights()));

        List<String> suspendedNos = suspended.stream()
                .map(SchedTaskCreateVO.SuspendedItem::getWorkOrderNo).toList();
        int schedulable = (int) orders.stream()
                .map(WorkOrder::getWorkOrderNo)
                .filter(no -> !suspendedNos.contains(no))
                .count();

        log.info("任务创建完成 taskNo={} 可排={} 挂起={} 耗时={}ms",
                task.getTaskNo(), schedulable, suspended.size(),
                System.currentTimeMillis() - begin);

        SchedTaskCreateVO vo = new SchedTaskCreateVO();
        vo.setTaskId(task.getId());
        vo.setTaskNo(task.getTaskNo());
        vo.setVersion(task.getVersion());
        vo.setSchedulableOrders(schedulable);
        vo.setSuspendedOrders(suspended.size());
        vo.setSuspendedDetail(suspended);
        vo.setCostMillis(System.currentTimeMillis() - begin);
        return vo;
    }

    @Override
    public List<TaskSummaryVO> listTaskSummaries() {
        return schedTaskMapper.selectSummaries();
    }

    @Override
    public List<SchedResultItemVO> listItems(Long taskId) {
        return listItems(taskId, null, null, null);
    }

    @Override
    public List<SchedResultItemVO> listItems(Long taskId, String workOrderNo, String equipCode, String date) {
        SchedResult result = resultMapper.selectOne(new LambdaQueryWrapper<SchedResult>()
                .eq(SchedResult::getTaskId, taskId)
                .eq(SchedResult::getPublishStatus, 1)
                .orderByDesc(SchedResult::getId)
                .last("LIMIT 1"));
        if (result == null) {
            return new ArrayList<>();
        }
        List<SchedResultItemVO> items = itemMapper.selectItemsByResultId(result.getId());
        // 规模只有几十条，过滤放在内存完成，避免为每种组合写一条 SQL
        return items.stream()
                .filter(i -> workOrderNo == null || workOrderNo.isBlank()
                        || workOrderNo.equals(i.getWorkOrderNo()))
                .filter(i -> equipCode == null || equipCode.isBlank()
                        || equipCode.equals(i.getEquipCode()))
                .filter(i -> date == null || date.isBlank()
                        || (i.getPlanStart() != null && date.equals(i.getPlanStart().toLocalDate().toString())))
                .toList();
    }

    @Override
    public List<java.util.Map<String, Object>> listConflicts(Long taskId) {
        SchedResult result = resultMapper.selectOne(new LambdaQueryWrapper<SchedResult>()
                .eq(SchedResult::getTaskId, taskId)
                .eq(SchedResult::getPublishStatus, 1)
                .orderByDesc(SchedResult::getId)
                .last("LIMIT 1"));
        List<java.util.Map<String, Object>> rows = new ArrayList<>();
        if (result == null) {
            return rows;
        }
        for (SchedConflict c : conflictMapper.selectList(new LambdaQueryWrapper<SchedConflict>()
                .eq(SchedConflict::getResultId, result.getId()))) {
            var wo = workOrderMapper.selectById(c.getWorkOrderId());
            var proc = processMapper.selectById(c.getProcessId());
            java.util.Map<String, Object> m = new java.util.LinkedHashMap<>();
            m.put("workOrderNo", wo == null ? "" : wo.getWorkOrderNo());
            m.put("processName", proc == null ? "" : proc.getProcessName());
            m.put("conflictDesc", c.getConflictDesc());
            rows.add(m);
        }
        return rows;
    }

    @Override
    @Cacheable(value = "equipment", key = "'all'")
    public List<Equipment> listEquipments() {
        return equipmentMapper.selectList(new LambdaQueryWrapper<Equipment>()
                .orderByAsc(Equipment::getEquipCode));
    }

    @Override
    @CacheEvict(value = "equipment", allEntries = true)
    public void updateEquipmentStatus(Long id, Integer status) {
        Equipment eq = equipmentMapper.selectById(id);
        if (eq == null) {
            throw BizException.paramInvalid("设备不存在：" + id);
        }
        if (status == null || status < 0 || status > 2) {
            throw BizException.paramInvalid("设备状态只能是 0 可用 / 1 维护中 / 2 停用");
        }
        eq.setStatus(status);
        equipmentMapper.updateById(eq);
        log.info("设备状态变更 code={} status={}", eq.getEquipCode(), status);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public SchedExecuteVO executeTask(Long taskId) {
        long begin = System.currentTimeMillis();
        SchedTask task = schedTaskMapper.selectById(taskId);
        if (task == null) {
            throw BizException.paramInvalid("排产任务不存在：" + taskId);
        }

        // 1. 还原策略参数：创建时逐项落的键值，这里原样读回
        List<SchedTaskParam> rows = paramMapper.selectList(new LambdaQueryWrapper<SchedTaskParam>()
                .eq(SchedTaskParam::getTaskId, taskId));
        Map<String, String> kv = rows.stream().collect(Collectors.toMap(
                SchedTaskParam::getParamKey,
                r -> r.getParamValue() == null ? "" : r.getParamValue()));
        SchedTaskCreateDTO.Param params = new SchedTaskCreateDTO.Param();
        params.setCrThreshold(new BigDecimal(kv.getOrDefault("crThreshold", "1.0")));
        params.setTimeGranularityMin(Integer.valueOf(kv.getOrDefault("timeGranularityMin", "30")));
        params.setSetupSameColorMin(Integer.valueOf(kv.getOrDefault("setupSameColorMin", "12")));
        params.setSetupChangeColorMin(Integer.valueOf(kv.getOrDefault("setupChangeColorMin", "48")));
        if (!kv.getOrDefault("softWeights", "").isBlank()) {
            params.setSoftWeights(readWeights(kv.get("softWeights")));
        }

        // 2. 装配输入：工单、工序、设备、班次、人员各一次查询
        List<WorkOrder> orders = workOrderMapper.selectByNos(readScope(task.getScopeJson()));
        // 齐套复核：创建时被挂起的工单不进入排产
        List<String> suspendedNos = checkReadiness(orders).stream()
                .map(SchedTaskCreateVO.SuspendedItem::getWorkOrderNo).toList();
        orders = orders.stream()
                .filter(o -> !suspendedNos.contains(o.getWorkOrderNo())).toList();
        List<Long> orderIds = orders.stream().map(WorkOrder::getId).toList();

        SchedInputDTO input = new SchedInputDTO();
        input.setOrders(orders);
        input.setProcesses(processMapper.selectByWorkOrderIds(orderIds));
        input.setEquipments(equipmentMapper.selectList(new LambdaQueryWrapper<Equipment>()
                .eq(Equipment::getStatus, 0)));
        input.setShifts(shiftMapper.selectList(null));
        input.setEmployees(employeeSkillMapper.selectList(null));
        input.setParams(params);
        input.setPlanStart(task.getLockBaseTime() != null
                ? task.getLockBaseTime() : LocalDateTime.now());

        // 3. 按 strategy_type 取实现并求解
        SchedulingStrategy strategy = strategyFactory.get(task.getStrategyType());
        SchedOutcome outcome = strategy.schedule(input);

        // 4. 同一任务重跑：复用结果主表行（task_id 唯一），先清明细再重写
        SchedResult result = resultMapper.selectOne(new LambdaQueryWrapper<SchedResult>()
                .eq(SchedResult::getTaskId, taskId).last("LIMIT 1"));
        if (result != null) {
            itemMapper.delete(new LambdaQueryWrapper<SchedResultItem>()
                    .eq(SchedResultItem::getResultId, result.getId()));
        } else {
            result = new SchedResult();
            result.setTaskId(taskId);
        }
        result.setMakespanHours(outcome.getMakespanHours());
        result.setAvgUtilization(outcome.getAvgUtilization());
        result.setOnTimeCount(outcome.getOnTimeCount());
        result.setDelayedCount(outcome.getDelayedCount());
        result.setSetupCount(outcome.getSetupCount());
        result.setConflictCount(outcome.getConflictCount());
        result.setParamSnapshot(snapshot(task, params));
        result.setPublishStatus(1);
        result.setCreateTime(LocalDateTime.now());
        if (result.getId() == null) {
            resultMapper.insert(result);
        } else {
            resultMapper.updateById(result);
        }

        for (PlanItem p : outcome.getItems()) {
            SchedResultItem item = new SchedResultItem();
            item.setResultId(result.getId());
            item.setWorkOrderId(p.getWorkOrderId());
            item.setProcessId(p.getProcessId());
            item.setEquipId(p.getEquipId());
            item.setEmployeeNo(p.getEmployeeNo());
            item.setPlanStart(p.getPlanStart());
            item.setPlanEnd(p.getPlanEnd());
            item.setSortKey(p.getSortKey());
            item.setRuleApplied(p.getRuleApplied());
            item.setConflictDesc(p.getConflictDesc());
            itemMapper.insert(item);
        }

        // 冲突说明单独存表，不混进计划明细
        conflictMapper.delete(new LambdaQueryWrapper<SchedConflict>()
                .eq(SchedConflict::getResultId, result.getId()));
        if (outcome.getConflicts() != null) {
            for (PlanItem c : outcome.getConflicts()) {
                SchedConflict cf = new SchedConflict();
                cf.setResultId(result.getId());
                cf.setWorkOrderId(c.getWorkOrderId());
                cf.setProcessId(c.getProcessId());
                cf.setConflictDesc(c.getConflictDesc());
                conflictMapper.insert(cf);
            }
        }

        task.setStatus(2);
        schedTaskMapper.updateById(task);

        log.info("排产执行完成 taskNo={} 策略={} 明细={} 工期={}h 耗时={}ms",
                task.getTaskNo(), task.getStrategyType(), outcome.getItems().size(),
                outcome.getMakespanHours(), System.currentTimeMillis() - begin);

        SchedExecuteVO vo = new SchedExecuteVO();
        vo.setTaskNo(task.getTaskNo());
        vo.setStrategyType(task.getStrategyType());
        vo.setMakespanHours(outcome.getMakespanHours());
        vo.setAvgUtilization(outcome.getAvgUtilization());
        vo.setOnTimeCount(outcome.getOnTimeCount());
        vo.setDelayedCount(outcome.getDelayedCount());
        vo.setSetupCount(outcome.getSetupCount());
        vo.setConflictCount(outcome.getConflictCount());
        vo.setItemCount(outcome.getItems().size());
        vo.setCostMillis(System.currentTimeMillis() - begin);
        return vo;
    }

    @Override
    public List<WorkOrder> listWorkOrders() {
        return workOrderMapper.selectList(new LambdaQueryWrapper<WorkOrder>()
                .eq(WorkOrder::getOrderStatus, 1)
                .orderByAsc(WorkOrder::getPriorityLevel)
                .orderByAsc(WorkOrder::getDueDate));
    }

    private List<String> readScope(String json) {
        try {
            return objectMapper.readValue(json, new TypeReference<List<String>>() {});
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("工单范围解析失败", e);
        }
    }

    private Map<String, BigDecimal> readWeights(String json) {
        try {
            return objectMapper.readValue(json, new TypeReference<Map<String, BigDecimal>>() {});
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("软约束权重解析失败", e);
        }
    }

    private String snapshot(SchedTask task, SchedTaskCreateDTO.Param params) {
        Map<String, Object> snap = new LinkedHashMap<>();
        snap.put("strategyType", task.getStrategyType());
        snap.put("crThreshold", params.getCrThreshold());
        snap.put("timeGranularityMin", params.getTimeGranularityMin());
        snap.put("setupSameColorMin", params.getSetupSameColorMin());
        snap.put("setupChangeColorMin", params.getSetupChangeColorMin());
        snap.put("softWeights", params.getSoftWeights());
        snap.put("lockBaseTime", task.getLockBaseTime());
        return toJson(snap);
    }

    /** 逐单判定齐套，返回被挂起的工单及原因 */
    private List<SchedTaskCreateVO.SuspendedItem> checkReadiness(List<WorkOrder> orders) {
        List<SchedTaskCreateVO.SuspendedItem> suspended = new ArrayList<>();
        if (orders.isEmpty()) {
            return suspended;
        }
        List<Long> ids = orders.stream().map(WorkOrder::getId).toList();
        Map<Long, MaterialReadiness> readyMap = readinessMapper.selectLatestByOrderIds(ids).stream()
                .collect(Collectors.toMap(MaterialReadiness::getWorkOrderId, r -> r, (a, b) -> a));
        for (WorkOrder wo : orders) {
            MaterialReadiness r = readyMap.get(wo.getId());
            if (r == null) {
                suspended.add(new SchedTaskCreateVO.SuspendedItem(wo.getWorkOrderNo(), "无齐套记录"));
            } else if (!Integer.valueOf(1).equals(r.getKeyItemReady())) {
                suspended.add(new SchedTaskCreateVO.SuspendedItem(wo.getWorkOrderNo(), "关键件未齐套"));
            } else if (r.getReadyRate() != null
                    && r.getReadyRate().compareTo(READINESS_THRESHOLD) < 0) {
                suspended.add(new SchedTaskCreateVO.SuspendedItem(wo.getWorkOrderNo(),
                        "齐套率 " + r.getReadyRate() + " 低于阈值 " + READINESS_THRESHOLD));
            }
        }
        return suspended;
    }

    /** 幂等查询：同策略、同工单范围、5 分钟内已建过任务 */
    private SchedTask findDuplicated(SchedTaskCreateDTO dto, String scopeJson) {
        return schedTaskMapper.selectOne(new LambdaQueryWrapper<SchedTask>()
                .eq(SchedTask::getStrategyType, dto.getStrategyType())
                .apply("scope_json = CAST({0} AS JSON)", scopeJson)
                .ge(SchedTask::getCreateTime, LocalDateTime.now().minusMinutes(5))
                .orderByDesc(SchedTask::getId)
                .last("LIMIT 1"));
    }

    /** 任务号：ST-yyyyMMdd-当天序号 */
    private String nextTaskNo() {
        String day = LocalDate.now().format(DateTimeFormatter.BASIC_ISO_DATE);
        Long count = schedTaskMapper.selectCount(new LambdaQueryWrapper<SchedTask>()
                .likeRight(SchedTask::getTaskNo, "ST-" + day));
        return "ST-" + day + "-" + String.format("%03d", count + 1);
    }

    private void saveParam(Long taskId, String key, String value, String json) {
        SchedTaskParam p = new SchedTaskParam();
        p.setTaskId(taskId);
        p.setParamKey(key);
        p.setParamValue(value);
        p.setParamJson(json);
        paramMapper.insert(p);
    }

    private String toJson(Object o) {
        try {
            return objectMapper.writeValueAsString(o);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("参数序列化失败", e);
        }
    }
}
