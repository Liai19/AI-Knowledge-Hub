package com.fitai.exception;

public class DocumentProcessException extends BusinessException {

    public DocumentProcessException(String message) {
        super(42201, message);
    }
}
