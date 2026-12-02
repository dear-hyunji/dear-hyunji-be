package com.dearhyunji.common.security;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.config.Customizer;
import org.springframework.security.web.SecurityFilterChain;

@Configuration(proxyBeanMethods = false)
public class SecurityConfig {

    // 명시적 컴포넌트 등록
    @Bean
    SecurityFilterChain securityFilterChain(HttpSecurity http,
            JsonAuthenticationEntryPoint authenticationEntryPoint,
            JsonAccessDeniedHandler accessDeniedHandler) throws Exception {

        http.authorizeHttpRequests(
            authorize -> authorize
                .requestMatchers("/error").permitAll()
                .requestMatchers(
                        "/v3/api-docs/**",
                        "/swagger-ui.html",
                        "/swagger-ui/**").permitAll()
                // 공개 GET 주소 4개
                .requestMatchers(HttpMethod.GET,
                                "/api/csrf",
                                "/api/trip-requests",
                                "/api/regions",
                                "/api/charge-packages").permitAll()
                // 공개 GET 4개를 제외한 /api/ 접근에는 로그인 필요
                .requestMatchers("/api/**").authenticated()
                // 그 밖의 주소는 막음
                .anyRequest().denyAll()
            )
            // CSRF 토큰을 XSRF-TOKEN 쿠키로 준 뒤 헤더 검증
            .csrf(
                    csrf -> csrf.spa()
            )
            .cors(Customizer.withDefaults())
            // 401, 403 에러 발생 시 핸들러와 연결
            .exceptionHandling(
                exceptions -> exceptions
                    // 401
                    .authenticationEntryPoint(authenticationEntryPoint)
                    // 403
                    .accessDeniedHandler(accessDeniedHandler)
            )
            // 세션은 필요할 때에만 생성
            .sessionManagement(
                session -> session
                    .sessionCreationPolicy(SessionCreationPolicy.IF_REQUIRED)
            )
            // 이메일 비밀번호 로그인 x
            // 브라우저 기본 로그인 팝업 해제
            .httpBasic(AbstractHttpConfigurer::disable)
            // 스프링 기본 로그인 페이지 해제
            .formLogin(AbstractHttpConfigurer::disable);

        return http.build();
    }
}
