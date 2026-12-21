package com.dearhyunji.guest.review.domain;

import org.springframework.http.HttpStatus;

import com.dearhyunji.common.exception.ErrorCode;

public enum ReviewErrorCode implements ErrorCode {
    INVALID_SCORE(HttpStatus.BAD_REQUEST, "점수는 0~100, 5점 단위예요."),
    REVIEW_TEXT_TOO_LONG(HttpStatus.BAD_REQUEST, "후기는 200자까지 쓸 수 있어요."),
    NOT_UNLOCKED(HttpStatus.FORBIDDEN, "도장을 써서 연 제안서만 후기를 쓸 수 있어요."),
    REVIEW_NOT_OPEN(HttpStatus.CONFLICT, "여행이 끝난 다음 날부터 후기를 쓸 수 있어요."),
    REVIEW_CLOSED(HttpStatus.CONFLICT, "후기를 쓸 수 있는 기간이 지났어요."),
    ALREADY_REVIEWED(HttpStatus.CONFLICT, "이미 후기를 남겼어요.");

    private final HttpStatus status;
    private final String message;

    ReviewErrorCode(HttpStatus status, String message) {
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

    private record Detailed(ReviewErrorCode base, String message) implements ErrorCode {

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
