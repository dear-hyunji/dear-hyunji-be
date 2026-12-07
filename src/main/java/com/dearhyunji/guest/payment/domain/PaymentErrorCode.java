package com.dearhyunji.guest.payment.domain;

import org.springframework.http.HttpStatus;

import com.dearhyunji.common.exception.ErrorCode;

public enum PaymentErrorCode implements ErrorCode {
    UNKNOWN_PACKAGE(HttpStatus.BAD_REQUEST, "없는 충전 상품이에요."),
    PAYMENT_FAILED(HttpStatus.PAYMENT_REQUIRED, "결제가 완료되지 않았어요. 다시 시도해 주세요."),
    PAYMENT_RESULT_UNKNOWN(HttpStatus.CONFLICT, "결제 결과를 확인하고 있어요. 잠시 후 같은 요청으로 다시 확인해 주세요.");

    private final HttpStatus status;
    private final String message;

    PaymentErrorCode(HttpStatus status, String message) {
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
