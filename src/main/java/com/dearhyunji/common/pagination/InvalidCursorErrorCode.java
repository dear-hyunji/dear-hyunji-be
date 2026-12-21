package com.dearhyunji.common.pagination;

import org.springframework.http.HttpStatus;

import com.dearhyunji.common.exception.ErrorCode;

public enum InvalidCursorErrorCode implements ErrorCode {
    INVALID_CURSOR(HttpStatus.BAD_REQUEST, "목록을 처음부터 다시 불러와 주세요.");

    private final HttpStatus status;
    private final String message;

    InvalidCursorErrorCode(HttpStatus status, String message) {
        this.status = status;
        this.message = message;
    }

    @Override
    public HttpStatus status() {
        return status;
    }

    @Override
    public String code() {
        return name();
    }

    @Override
    public String message() {
        return message;
    }
}
