// 로그인 상태 관련 HTTP 진입점

// 소셜 로그인 + 서버 세션 쿠키
// 브라우저가 쿠키를 자동으로 붙여서 보내기 때문에 CSRF방어가 필요하다.
// "현지에게"는 로그인 없이 둘러볼 수 있다.
// "유빈이에게"는 로그인 없이 둘러볼 수 없다.



package com.dearhyunji.auth.controller;

import org.springframework.http.HttpStatus;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
// 앱 시작, 로그인, 로그아웃 뒤에 GET] /api/csrf
@RequestMapping("/api/csrf")
public class CsrfController {

    // 문제: ResponseEntity.noContent()는 실행 중에만 204, springdoc이 못 읽어서 Swagger엔 200으로 표시됐다.
    // 수정: void + @ResponseStatus(NO_CONTENT)로 204를 선언, 실제 응답과 문서가 같은 값을 본다.
    @GetMapping
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void csrf(CsrfToken csrfToken) {

        // 토큰 1회 읽기: XSRF-TOKEN 쿠키 발급, 응답에 담긴다.
        csrfToken.getToken();
    }
}
