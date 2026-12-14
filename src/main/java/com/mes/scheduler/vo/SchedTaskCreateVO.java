package com.mes.scheduler.vo;

import lombok.Data;

import java.util.List;

/**
 * 排产任务创建结果。
 * 同时返回可排与挂起的工单号，让计划员一眼看到“哪几张进得来、哪几张没进来”。
 */
@Data
public class SchedTaskCreateVO {

    /** 任务主键，前端拿它直接触发执行 */
    private Long taskId;

    private String taskNo;

    private Integer version;

    /** 可排工单数 */
    private Integer schedulableOrders;

    /** 挂起工单数 */
    private Integer suspendedOrders;

    /** 挂起明细：工单号 + 原因 */
    private List<SuspendedItem> suspendedDetail;

    /** 接口耗时，毫秒 */
    private Long costMillis;

    @Data
    public static class SuspendedItem {
        private String workOrderNo;
        private String reason;

        public SuspendedItem(String workOrderNo, String reason) {
            this.workOrderNo = workOrderNo;
            this.reason = reason;
        }
    }
}
