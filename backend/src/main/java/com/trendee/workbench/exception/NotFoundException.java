package com.trendee.workbench.exception;

/** 资源不存在（任务、capture、job、巡检批次等），由全局异常处理映射为 HTTP 404。 */
public class NotFoundException extends RuntimeException {

    public NotFoundException(String message) {
        super(message);
    }
}
