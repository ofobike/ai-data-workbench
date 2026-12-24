package com.trendee.workbench.exception;

/** AI 调用、JSON 解析或证据校验失败时抛出，异步 job 会捕获并落库为 FAILED。 */
public class AnalysisException extends RuntimeException {

    public AnalysisException(String message) {
        super(message);
    }

    public AnalysisException(String message, Throwable cause) {
        super(message, cause);
    }
}
