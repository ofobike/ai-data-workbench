package com.trendee.workbench.exception;

// 资源不存在，全局异常处理会转 404。
public class NotFoundException extends RuntimeException {

    public NotFoundException(String message) {
        super(message);
    }
}
