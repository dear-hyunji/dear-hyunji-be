package com.dearhyunji.guest.myplan.domain;

import org.springframework.http.HttpStatus;

import com.dearhyunji.common.exception.ErrorCode;

public enum MyPlanErrorCode implements ErrorCode {
    INVALID_MY_PLAN(HttpStatus.BAD_REQUEST, "내 일정 내용을 확인해 주세요."),
    NOT_UNLOCKED(HttpStatus.FORBIDDEN, "열어 본 칸만 내 일정에 담을 수 있어요.");

    private final HttpStatus status;
    private final String message;

    MyPlanErrorCode(HttpStatus status, String message) {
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
