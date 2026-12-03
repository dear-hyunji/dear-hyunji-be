package com.dearhyunji.planner.profile.domain;

import org.springframework.http.HttpStatus;

import com.dearhyunji.common.exception.ErrorCode;

public enum PlannerProfileErrorCode implements ErrorCode {
    REGION_REQUIRED(HttpStatus.BAD_REQUEST, "활동 지역을 선택해 주세요."),
    GUEST_SETUP_REQUIRED(HttpStatus.CONFLICT, "여행자 최초 설정을 먼저 완료해 주세요."),
    PLANNER_PROFILE_NOT_FOUND(HttpStatus.NOT_FOUND, "플래너 프로필을 찾을 수 없습니다."),
    PLANNER_ALREADY_ONBOARDED(HttpStatus.CONFLICT, "이미 플래너 온보딩을 마쳤습니다."),
    REGION_CHANGE_TOO_SOON(HttpStatus.TOO_MANY_REQUESTS, "활동 지역은 30일에 한 번 변경할 수 있습니다.");

    private final HttpStatus status;
    private final String message;

    PlannerProfileErrorCode(HttpStatus status, String message) {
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
