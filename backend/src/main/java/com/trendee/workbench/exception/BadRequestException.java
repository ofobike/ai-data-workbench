package com.trendee.workbench.exception;

// 参数或业务前置条件不合法，全局异常处理会转 400。
public class BadRequestException extends RuntimeException {

    public BadRequestException(String message) {
        super(message);
    }
}
