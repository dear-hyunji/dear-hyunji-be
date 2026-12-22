package com.dearhyunji.guest.triprequest.domain;

import org.springframework.http.HttpStatus;

import com.dearhyunji.common.exception.ErrorCode;

public enum TripRequestErrorCode implements ErrorCode {
    REGION_REQUIRED(HttpStatus.BAD_REQUEST, "여행할 권역을 하나 이상 골라 주세요."),
    TOO_MANY_REGIONS(HttpStatus.BAD_REQUEST, "권역은 3개까지 고를 수 있어요."),
    DUPLICATE_REGION(HttpStatus.BAD_REQUEST, "같은 권역은 한 번만 고를 수 있어요."),
    INVALID_DATES(HttpStatus.BAD_REQUEST, "오는 날은 가는 날보다 빠를 수 없어요."),
    OVERLAPPING_REGION_DATES(HttpStatus.BAD_REQUEST, "권역끼리 날짜가 겹치지 않게 골라 주세요. 이동하는 날 하루만 겹칠 수 있어요."),
    PAST_DATE(HttpStatus.BAD_REQUEST, "지난 날짜는 의뢰할 수 없어요."),
    TRIP_TOO_LONG(HttpStatus.BAD_REQUEST, "여행 기간은 6박 7일까지 의뢰할 수 있어요."),
    NO_PEOPLE(HttpStatus.BAD_REQUEST, "인원을 한 명 이상 입력해 주세요."),
    NO_PURPOSE(HttpStatus.BAD_REQUEST, "여행 목적을 하나 이상 골라 주세요."),
    INVALID_PURPOSE(HttpStatus.BAD_REQUEST, "고를 수 없는 여행 목적이에요."),
    INVALID_TRANSPORT(HttpStatus.BAD_REQUEST, "고를 수 없는 이동수단이에요."),
    ALL_TRANSPORTS_EXCLUDED(HttpStatus.BAD_REQUEST, "이동수단은 하나 이상 남겨 주세요."),
    INVALID_BUDGET(HttpStatus.BAD_REQUEST, "인당 경비는 0원부터 1,000만 원까지 원 단위로 입력해 주세요."),
    NOTES_TOO_LONG(HttpStatus.BAD_REQUEST, "요청사항은 1000자까지 쓸 수 있어요."),
    INVALID_CLARIFICATION(HttpStatus.BAD_REQUEST, "AI 되묻기 답을 다시 골라 주세요."),
    REQUEST_CLOSED(HttpStatus.CONFLICT, "마감된 의뢰서예요."),
    REQUEST_LOCKED(HttpStatus.CONFLICT, "제안을 받은 의뢰서는 고치거나 지울 수 없어요. 이 의뢰서로 새로 써 주세요."),
    SELF_PROPOSAL(HttpStatus.FORBIDDEN, "내 의뢰서에는 제안할 수 없어요.");

    private final HttpStatus status;
    private final String message;

    TripRequestErrorCode(HttpStatus status, String message) {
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
