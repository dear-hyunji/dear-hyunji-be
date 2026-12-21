package com.dearhyunji.guest.wallet.domain;

import org.springframework.http.HttpStatus;

import com.dearhyunji.common.exception.ErrorCode;

public enum WalletErrorCode implements ErrorCode {
    // 도장 부족 → 402. 프론트는 이걸 보고 충전 화면으로 보낸다.
    INSUFFICIENT_STAMPS(HttpStatus.PAYMENT_REQUIRED, "도장이 모자라요."),
    WALLET_NOT_FOUND(HttpStatus.NOT_FOUND, "지갑을 찾을 수 없어요."),
    LEDGER_ENTRY_NOT_FOUND(HttpStatus.NOT_FOUND, "원장 기록을 찾을 수 없어요."),
    NOT_REVERSIBLE(HttpStatus.CONFLICT, "되돌릴 수 없는 원장 기록이에요."),
    // 정정은 한 번만. DB의 reversal_of_id UNIQUE로도 한 번 더 막는다.
    ALREADY_REVERSED(HttpStatus.CONFLICT, "이미 되돌린 원장 기록이에요.");

    private final HttpStatus status;
    private final String message;

    WalletErrorCode(HttpStatus status, String message) {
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
