package com.trendee.workbench.common;

import org.slf4j.MDC;

// 统一响应体：code=0 成功；traceId 和日志 MDC 里的一致。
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
