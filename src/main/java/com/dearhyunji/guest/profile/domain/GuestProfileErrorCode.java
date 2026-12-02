package com.dearhyunji.guest.profile.domain;

import org.springframework.http.HttpStatus;

import com.dearhyunji.common.exception.ErrorCode;

public enum GuestProfileErrorCode implements ErrorCode {
    INVALID_NICKNAME(HttpStatus.BAD_REQUEST, "닉네임은 2~12자의 한글, 영문, 숫자만 쓸 수 있어요."),
    REGION_REQUIRED(HttpStatus.BAD_REQUEST, "지역을 선택해 주세요."),
    REQUIRED_TERMS_NOT_AGREED(HttpStatus.BAD_REQUEST, "만 14세 이상 확인과 필수 약관에 모두 동의해 주세요."),
    // 설정 두 번 → 409. 새로고침·더블 클릭으로 두 번 들어와도 프로필 1개.
    SETUP_ALREADY_DONE(HttpStatus.CONFLICT, "이미 첫 정보 설정을 마쳤어요.");

    private final HttpStatus status;
    private final String message;

    GuestProfileErrorCode(HttpStatus status, String message) {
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
