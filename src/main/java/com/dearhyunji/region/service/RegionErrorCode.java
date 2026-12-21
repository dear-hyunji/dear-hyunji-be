package com.dearhyunji.region.service;

import com.dearhyunji.common.exception.ErrorCode;

import org.springframework.http.HttpStatus;

public enum RegionErrorCode implements ErrorCode {
    REGION_NOT_FOUND(HttpStatus.NOT_FOUND, "지역을 찾을 수 없습니다."),
    REGION_INVALID(HttpStatus.BAD_REQUEST, "선택할 수 없는 여행권역입니다.");

    private final HttpStatus status;
    private final String message;

    RegionErrorCode(HttpStatus status, String message) {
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
