package com.fitai.exception;

import lombok.Getter;

@Getter
public class UnauthorizedException extends RuntimeException {

    private final int code;

    public UnauthorizedException(String message) {
        this(40101, message);
    }

    public UnauthorizedException(int code, String message) {
        super(message);
        this.code = code;
    }
}
