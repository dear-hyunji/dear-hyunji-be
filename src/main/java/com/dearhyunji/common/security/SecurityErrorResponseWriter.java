package com.dearhyunji.common.security;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

import jakarta.servlet.http.HttpServletResponse;

import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;

import com.dearhyunji.common.exception.ErrorResponse;

import tools.jackson.databind.json.JsonMapper;

// 401/403 핸들러가 같이 쓰는 JSON 응답 도우미
// 보안 필터는 컨트롤러보다 앞에서 동작 → GlobalExceptionHandler(@RestControllerAdvice)가 처리 못 함
// 그래서 응답을 직접 써야 하고, 두 핸들러의 같은 코드를 여기 모음
@Component
public class SecurityErrorResponseWriter {

    // 스프링 부트가 만들어 둔 JSON 변환기 (Jackson 3)
    private final JsonMapper jsonMapper;

    public SecurityErrorResponseWriter(JsonMapper jsonMapper) {
        this.jsonMapper = jsonMapper;
    }

    public void write(HttpServletResponse response, SecurityErrorCode errorCode) throws IOException {
        // 상태 코드 (401 / 403)
        response.setStatus(errorCode.status().value());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        // UTF-8 지정 안 하면 한글 메시지가 깨질 수 있음
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        // 기존 ErrorResponse {code, message} 그대로 사용
        jsonMapper.writeValue(response.getOutputStream(), ErrorResponse.from(errorCode));
    }
}
