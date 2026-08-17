package com.fitai.exception;

import lombok.Getter;

/**
 * 业务异常基类，统一由 GlobalExceptionHandler 处理。
 */
@Getter
public class BusinessException extends RuntimeException {

    private final int code;

    public BusinessException(int code, String message) {
        super(message);
        this.code = code;
    }

    public BusinessException(String message) {
        this(40000, message);
    }
}
