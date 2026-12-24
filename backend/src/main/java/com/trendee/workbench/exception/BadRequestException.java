package com.trendee.workbench.exception;

/** 参数或业务前置条件非法（含 seed 校验失败），由全局异常处理映射为 HTTP 400。 */
public class BadRequestException extends RuntimeException {

    public BadRequestException(String message) {
        super(message);
    }
}
