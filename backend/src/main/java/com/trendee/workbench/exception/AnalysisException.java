package com.trendee.workbench.exception;

// 模型调用、JSON 解析或证据校验失败时抛这个，异步 job 会记 FAILED。
public class AnalysisException extends RuntimeException {

    public AnalysisException(String message) {
        super(message);
    }

    public AnalysisException(String message, Throwable cause) {
        super(message, cause);
    }
}
