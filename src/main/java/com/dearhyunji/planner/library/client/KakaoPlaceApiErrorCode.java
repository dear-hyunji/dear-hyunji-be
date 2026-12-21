package com.dearhyunji.planner.library.client;

import org.springframework.http.HttpStatus;

import com.dearhyunji.common.exception.ErrorCode;

public enum KakaoPlaceApiErrorCode implements ErrorCode {
    KAKAO_PLACE_API_ERROR(HttpStatus.BAD_GATEWAY, "카카오 장소 검색 응답을 처리할 수 없어요."),
    KAKAO_PLACE_API_UNAVAILABLE(HttpStatus.SERVICE_UNAVAILABLE, "카카오 장소 검색을 지금 사용할 수 없어요."),
    KAKAO_PLACE_API_TIMEOUT(HttpStatus.GATEWAY_TIMEOUT, "카카오 장소 검색 응답 시간이 초과됐어요.");

    private final HttpStatus status;
    private final String message;

    KakaoPlaceApiErrorCode(HttpStatus status, String message) {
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
