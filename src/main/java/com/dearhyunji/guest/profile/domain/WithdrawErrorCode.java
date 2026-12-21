package com.dearhyunji.guest.profile.domain;

import org.springframework.http.HttpStatus;

import com.dearhyunji.common.exception.ErrorCode;

public enum WithdrawErrorCode implements ErrorCode {
    // 결제가 끝나기 전에 탈퇴하면 결과가 나중에 와도 도장을 줄 사람이 없다.
    PAYMENT_IN_PROGRESS(HttpStatus.CONFLICT, "끝나지 않은 결제가 있어요. 잠시 뒤 다시 시도해 주세요."),
    // 현지(플래너) 쪽 정리(구독·제안서·정산)는 아직 없어서 막는다.
    PLANNER_PROFILE_EXISTS(HttpStatus.CONFLICT, "현지로 활동 중인 계정은 아직 탈퇴할 수 없어요.");

    private final HttpStatus status;
    private final String message;

    WithdrawErrorCode(HttpStatus status, String message) {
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
