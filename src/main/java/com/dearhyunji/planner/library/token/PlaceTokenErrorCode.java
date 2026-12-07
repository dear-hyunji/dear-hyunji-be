package com.dearhyunji.planner.library.token;

import org.springframework.http.HttpStatus;

import com.dearhyunji.common.exception.ErrorCode;

public enum PlaceTokenErrorCode implements ErrorCode {
    INVALID_PLACE_TOKEN(HttpStatus.BAD_REQUEST, "장소 선택 정보가 올바르지 않아요. 다시 검색해 주세요."),
    PLACE_TOKEN_EXPIRED(HttpStatus.BAD_REQUEST, "장소 선택 시간이 지났어요. 다시 검색해 주세요.");

    private final HttpStatus status;
    private final String message;

    PlaceTokenErrorCode(HttpStatus status, String message) {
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
