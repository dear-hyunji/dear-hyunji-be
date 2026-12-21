package com.dearhyunji.common.security;

import java.io.IOException;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.web.access.AccessDeniedHandler;
import org.springframework.security.web.csrf.CsrfException;
import org.springframework.stereotype.Component;

// 막힌 요청에 403 JSON 응답
// CSRF 토큰 문제 → CSRF_INVALID (토큰 다시 받고 재시도하면 해결)
// 그 밖의 권한 없음 → FORBIDDEN
@Component
public class JsonAccessDeniedHandler implements AccessDeniedHandler {

    private final SecurityErrorResponseWriter writer;

    public JsonAccessDeniedHandler(SecurityErrorResponseWriter writer) {
        this.writer = writer;
    }

    @Override
    public void handle(HttpServletRequest request, HttpServletResponse response,
            AccessDeniedException accessDeniedException) throws IOException {
        // 스프링은 CSRF 실패도 AccessDenied로 넘겨줌 → CsrfException인지 확인해서 나눔
        SecurityErrorCode errorCode = accessDeniedException instanceof CsrfException
                ? SecurityErrorCode.CSRF_INVALID
                : SecurityErrorCode.FORBIDDEN;
        writer.write(response, errorCode);
    }
}
