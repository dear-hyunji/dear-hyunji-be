package com.dearhyunji.common.security;

import java.io.IOException;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import org.springframework.security.core.AuthenticationException;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.stereotype.Component;

// 로그인 안 한 사용자가 보호된 API를 부르면 401 LOGIN_REQUIRED JSON 응답
// 기본값은 로그인 페이지로 리다이렉트 → SPA에서는 못 씀
// 프론트는 이 코드를 보고 로그인 화면으로 보냄
@Component
public class JsonAuthenticationEntryPoint implements AuthenticationEntryPoint {

    private final SecurityErrorResponseWriter writer;

    public JsonAuthenticationEntryPoint(SecurityErrorResponseWriter writer) {
        this.writer = writer;
    }

    // 인증이 필요한데 인증 정보가 없을 때 스프링이 호출
    @Override
    public void commence(HttpServletRequest request, HttpServletResponse response,
            AuthenticationException authException) throws IOException {
        writer.write(response, SecurityErrorCode.LOGIN_REQUIRED);
    }
}
