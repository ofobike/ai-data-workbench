package com.trendee.workbench.common;

import org.slf4j.MDC;

/**
 * 所有 REST 接口统一的响应包装：code=0 表示成功，非 0 表示业务/系统错误。
 * traceId 与日志 MDC 中的 traceId 一致，便于从响应定位日志。
 */
public record ApiResponse<T>(int code, String message, T data, String traceId) {

    public static <T> ApiResponse<T> ok(T data) {
        return new ApiResponse<>(0, "ok", data, currentTraceId());
    }

    public static <T> ApiResponse<T> accepted(T data) {
        return new ApiResponse<>(0, "accepted", data, currentTraceId());
    }

    public static <T> ApiResponse<T> fail(int code, String message) {
        return new ApiResponse<>(code, message, null, currentTraceId());
    }

    private static String currentTraceId() {
        String traceId = MDC.get("traceId");
        return traceId == null ? "-" : traceId;
    }
}
