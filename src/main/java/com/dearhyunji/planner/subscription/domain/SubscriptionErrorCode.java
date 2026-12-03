package com.dearhyunji.planner.subscription.domain;

import org.springframework.http.HttpStatus;

import com.dearhyunji.common.exception.ErrorCode;

public enum SubscriptionErrorCode implements ErrorCode {
    TRIAL_ALREADY_USED(HttpStatus.CONFLICT, "무료 체험은 소셜 계정당 한 번만 사용할 수 있습니다.");

    private final HttpStatus status;
    private final String message;

    SubscriptionErrorCode(HttpStatus status, String message) {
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
