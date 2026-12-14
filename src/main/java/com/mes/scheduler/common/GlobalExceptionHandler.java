package com.mes.scheduler.common;

import lombok.extern.slf4j.Slf4j;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import org.slf4j.MDC;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * 全局异常处理：把校验异常与业务异常统一转成 R，并附带 traceId。
 */
@Slf4j
@RestControllerAdvice
public class GlobalExceptionHandler {

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public R<Map<String, Object>> handleValid(MethodArgumentNotValidException e) {
        FieldError fe = e.getBindingResult().getFieldError();
        String field = fe == null ? "unknown" : fe.getField();
        Object rejected = fe == null ? null : fe.getRejectedValue();
        R<Map<String, Object>> r = R.fail(40003, fe == null ? "参数校验失败" : fe.getDefaultMessage());
        Map<String, Object> detail = new HashMap<>();
        detail.put("field", field);
        detail.put("rejectedValue", rejected);
        r.setData(detail);
        r.setTraceId(traceId());
        log.warn("参数校验失败 field={} rejected={}", field, rejected);
        return r;
    }

    @ExceptionHandler(BizException.class)
    public R<Void> handleBiz(BizException e) {
        R<Void> r = R.fail(e.getCode(), e.getMessage());
        r.setTraceId(traceId());
        log.warn("业务异常 code={} msg={}", e.getCode(), e.getMessage());
        return r;
    }

    @ExceptionHandler(Exception.class)
    public R<Void> handleOther(Exception e) {
        R<Void> r = R.fail(50000, "系统繁忙，请稍后重试");
        r.setTraceId(traceId());
        log.error("未捕获异常", e);
        return r;
    }

    /** 优先取过滤器写入的 traceId，保证响应与日志能对上 */
    private String traceId() {
        String id = MDC.get(TraceIdFilter.MDC_KEY);
        return id != null ? id : UUID.randomUUID().toString();
    }
}
