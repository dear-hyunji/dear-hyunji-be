package com.dearhyunji.common.security;

import org.springframework.http.HttpStatus;

import com.dearhyunji.common.exception.ErrorCode;

// 보안 필터에서 쓰는 에러 코드 모음 (docs/errors.md)
// CommonErrorCode(정현님 영역)는 고치지 않고 common/security에 따로 둠
// 같은 ErrorCode 규격이라 응답 모양은 {code, message}로 동일
public enum SecurityErrorCode implements ErrorCode {
    // 401: 로그인 안 됨 / 세션 만료
    LOGIN_REQUIRED(HttpStatus.UNAUTHORIZED, "로그인이 필요합니다."),
    // 403: 로그인은 했지만 권한 없음
    FORBIDDEN(HttpStatus.FORBIDDEN, "접근 권한이 없습니다."),
    // 403: CSRF 토큰 없음 / 틀림 → 프론트는 GET /api/csrf 후 재시도
    CSRF_INVALID(HttpStatus.FORBIDDEN, "CSRF 토큰이 없거나 올바르지 않습니다.");

    private final HttpStatus status;
    private final String message;

    SecurityErrorCode(HttpStatus status, String message) {
        this.status = status;
        this.message = message;
    }

    @Override
    public HttpStatus status() {
        return status;
    }

    // enum 이름이 그대로 응답의 code 값
    @Override
    public String code() {
        return name();
    }

    @Override
    public String message() {
        return message;
    }
}
