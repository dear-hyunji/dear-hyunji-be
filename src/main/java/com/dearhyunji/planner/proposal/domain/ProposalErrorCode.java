package com.dearhyunji.planner.proposal.domain;

import org.springframework.http.HttpStatus;

import com.dearhyunji.common.exception.ErrorCode;

public enum ProposalErrorCode implements ErrorCode {
    INVALID_PROPOSAL_DRAFT(HttpStatus.BAD_REQUEST, "제안서 내용이 올바르지 않아요."),
    MAP_PLACE_REQUIRED(HttpStatus.BAD_REQUEST, "지도 검색 결과나 장소함에서 장소를 골라 주세요."),
    VALIDATION_FAILED(HttpStatus.UNPROCESSABLE_CONTENT, "제출 전에 고쳐야 할 내용이 있어요."),
    PROPOSAL_LOCKED(HttpStatus.CONFLICT, "열람된 제안서는 고칠 수 없어요."),
    ALREADY_PROPOSED(HttpStatus.CONFLICT, "이 의뢰서에는 이미 제안서가 있어요. 새로고침해 주세요.");

    private final HttpStatus status;
    private final String message;

    ProposalErrorCode(HttpStatus status, String message) {
        this.status = status;
        this.message = message;
    }

    /** 같은 code로 상황에 맞는 문장을 보낸다. message는 사용자에게 그대로 보여도 되는 문장만 넣는다. */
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

    private record Detailed(ProposalErrorCode base, String message) implements ErrorCode {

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
