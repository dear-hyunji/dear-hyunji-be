package com.dearhyunji.guest.profile.domain;

import org.springframework.http.HttpStatus;

import com.dearhyunji.common.exception.ErrorCode;

public enum GuestProfileErrorCode implements ErrorCode {
    INVALID_NICKNAME(HttpStatus.BAD_REQUEST, "닉네임은 2~12자의 한글, 영문, 숫자만 쓸 수 있어요."),
    REGION_REQUIRED(HttpStatus.BAD_REQUEST, "지역을 선택해 주세요."),
    REQUIRED_TERMS_NOT_AGREED(HttpStatus.BAD_REQUEST, "만 14세 이상 확인과 필수 약관에 모두 동의해 주세요."),
    // 로그인은 했지만 첫 정보 설정 전. 프로필이 없으면 의뢰서·지갑 주인을 정할 수 없어서 막는다.
    // 권한 문제가 아니라 상태 문제라 409. Planner 온보딩의 같은 코드와 이름·상태를 맞춤.
    SETUP_REQUIRED(HttpStatus.CONFLICT, "여행자 최초 설정을 먼저 완료해 주세요."),
    // 설정 두 번 → 409. 새로고침·더블 클릭으로 두 번 들어와도 프로필 1개.
    SETUP_ALREADY_DONE(HttpStatus.CONFLICT, "이미 첫 정보 설정을 마쳤어요."),
    REGION_CHANGE_TOO_SOON(HttpStatus.TOO_MANY_REQUESTS, "지역은 30일에 한 번만 바꿀 수 있어요.");

    private final HttpStatus status;
    private final String message;

    GuestProfileErrorCode(HttpStatus status, String message) {
        this.status = status;
        this.message = message;
    }

    public ErrorCode withMessage(String detail) {
        return new Detailed(this, detail);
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

    private record Detailed(GuestProfileErrorCode base, String message) implements ErrorCode {

        @Override
        public HttpStatus status() {
            return base.status();
        }

        @Override
        public String code() {
            return base.code();
        }
    }
}
