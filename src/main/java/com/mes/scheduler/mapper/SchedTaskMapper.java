package com.mes.scheduler.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.mes.scheduler.entity.SchedTask;
import com.mes.scheduler.vo.TaskSummaryVO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

@Mapper
public interface SchedTaskMapper extends BaseMapper<SchedTask> {

    /** 任务 + 最新结果统计，一条 SQL 取回，按创建时间倒序 */
    @Select("""
            SELECT t.id                      AS taskId,
                   t.task_no                 AS taskNo,
                   t.strategy_type           AS strategyType,
                   t.status                  AS status,
                   t.create_time             AS createTime,
                   JSON_LENGTH(t.scope_json)  AS orderCount,
                   r.makespan_hours          AS makespanHours,
                   r.avg_utilization         AS avgUtilization,
                   r.on_time_count           AS onTimeCount,
                   r.delayed_count           AS delayedCount,
                   r.setup_count             AS setupCount,
                   r.conflict_count          AS conflictCount,
                   (SELECT COUNT(*) FROM t_sched_result_item i
                     WHERE i.result_id = r.id) AS itemCount
            FROM t_sched_task t
                     LEFT JOIN t_sched_result r
                               ON r.task_id = t.id AND r.publish_status = 1
            ORDER BY t.id DESC
            """)
    List<TaskSummaryVO> selectSummaries();

    /** 按任务号取最新版本，幂等校验与重跑定位用 */
    @Select("SELECT * FROM t_sched_task WHERE task_no = #{taskNo} ORDER BY version DESC LIMIT 1")
    SchedTask selectLatestByTaskNo(@Param("taskNo") String taskNo);
}
