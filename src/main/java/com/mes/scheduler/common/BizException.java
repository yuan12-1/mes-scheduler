package com.mes.scheduler.common;

import lombok.Getter;

/**
 * 业务异常。错误码约定：
 * 40001 工单不存在  40002 工单状态不允许排产  40003 参数非法
 * 40004 工单范围为空  40005 冻结边界不合理  40901 重复提交
 */
@Getter
public class BizException extends RuntimeException {

    private final int code;

    public BizException(int code, String message) {
        super(message);
        this.code = code;
    }

    public static BizException orderNotFound(String orderNo) {
        return new BizException(40001, "工单[" + orderNo + "]不存在");
    }

    public static BizException statusInvalid(String orderNo, int status) {
        return new BizException(40002, "工单[" + orderNo + "]当前状态为" + status + "，不允许排产");
    }

    public static BizException paramInvalid(String message) {
        return new BizException(40003, message);
    }

    public static BizException emptyScope() {
        return new BizException(40004, "至少选择一张工单");
    }

    public static BizException lockTimeInvalid() {
        return new BizException(40005, "冻结边界晚于最早交期，请检查");
    }

    public static BizException duplicated(String taskNo) {
        return new BizException(40901, "任务重复提交，已返回首次任务号[" + taskNo + "]");
    }
}
