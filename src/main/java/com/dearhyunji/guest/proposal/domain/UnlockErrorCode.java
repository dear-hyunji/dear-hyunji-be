package com.dearhyunji.guest.proposal.domain;

import org.springframework.http.HttpStatus;

import com.dearhyunji.common.exception.ErrorCode;

public enum UnlockErrorCode implements ErrorCode {
    ALREADY_UNLOCKED(HttpStatus.CONFLICT, "이미 열었어요."),
    REQUEST_NOT_OPEN_FOR_UNLOCK(HttpStatus.CONFLICT, "여행이 끝난 의뢰서의 제안서는 열 수 없어요.");

    private final HttpStatus status;
    private final String message;

    UnlockErrorCode(HttpStatus status, String message) {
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
