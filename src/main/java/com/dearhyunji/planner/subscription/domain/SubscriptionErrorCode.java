package com.dearhyunji.planner.subscription.domain;

import org.springframework.http.HttpStatus;

import com.dearhyunji.common.exception.ErrorCode;

public enum SubscriptionErrorCode implements ErrorCode {
    TRIAL_ALREADY_USED(HttpStatus.CONFLICT, "무료 체험은 소셜 계정당 한 번만 사용할 수 있습니다."),
    ALREADY_PREMIUM(HttpStatus.CONFLICT, "이미 프리미엄을 이용 중입니다."),
    SUBSCRIPTION_NOT_IN_PROGRESS(HttpStatus.CONFLICT, "이용 중인 체험이나 프리미엄 구독이 없습니다."),
    PREMIUM_PRODUCT_UNAVAILABLE(HttpStatus.CONFLICT, "지금은 프리미엄 상품을 구매할 수 없습니다."),
    INVALID_SUBSCRIPTION_PLAN(HttpStatus.BAD_REQUEST, "구매할 수 있는 요금제는 PREMIUM뿐입니다."),
    AUTO_RENEW_REQUIRED(HttpStatus.BAD_REQUEST, "자동 갱신 여부를 보내 주세요.");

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
