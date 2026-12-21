package com.dearhyunji.common.security;

import java.util.List;

import org.springframework.context.annotation.Bean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.config.Customizer;
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.logout.HttpStatusReturningLogoutSuccessHandler;

import com.dearhyunji.auth.security.AccountOAuth2UserService;
import com.dearhyunji.auth.security.LoginRedirectPolicy;
import com.dearhyunji.auth.security.OAuthLoginFailureHandler;
import com.dearhyunji.auth.security.OAuthLoginSuccessHandler;
import com.dearhyunji.auth.security.RedirectSavingAuthorizationRequestResolver;

// 웹 서버 없이 띄우는 배치·적재 실행(license-import 등)에는 HttpSecurity가 없어 보안 필터 체인을 만들지 않는다.
@ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
@Configuration(proxyBeanMethods = false)
public class SecurityConfig {

    // 명시적 컴포넌트 등록
    @Bean
    SecurityFilterChain securityFilterChain(HttpSecurity http,
            JsonAuthenticationEntryPoint authenticationEntryPoint,
            JsonAccessDeniedHandler accessDeniedHandler,
            ClientRegistrationRepository clientRegistrationRepository,
            LoginRedirectPolicy loginRedirectPolicy,
            AccountOAuth2UserService accountOAuth2UserService,
            OAuthLoginSuccessHandler oauthLoginSuccessHandler,
            OAuthLoginFailureHandler oauthLoginFailureHandler,
            List<ApiSecurityCustomizer> securityCustomizers) throws Exception {

        http.authorizeHttpRequests(
            authorize -> authorize
                .requestMatchers("/error").permitAll()
                .requestMatchers(
                        "/v3/api-docs/**",
                        "/swagger-ui.html",
                        "/swagger-ui/**").permitAll()
                // 소셜 로그인 시작 주소와 제공자가 돌려보내는 callback 주소는 로그인 전이니까 공개
                .requestMatchers("/oauth2/authorization/*", "/login/oauth2/code/*").permitAll()
                // 비로그인도 loggedIn: false를 받아야 해서 공개
                .requestMatchers(HttpMethod.GET, "/api/me").permitAll()
                // mock 로그인(local·test 프로필에만 컨트롤러 있음, 운영은 404)
                .requestMatchers(HttpMethod.POST, "/api/auth/*/mock-login").permitAll()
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
            // 구글·네이버 로그인 연결
            // 시작할 때 돌아갈 주소 저장 → 사용자 정보로 Account 연결 → 성공·실패 시 프론트로 redirect
            .oauth2Login(
                oauth2 -> oauth2
                    .authorizationEndpoint(
                        authorization -> authorization.authorizationRequestResolver(
                            new RedirectSavingAuthorizationRequestResolver(
                                clientRegistrationRepository, loginRedirectPolicy)))
                    .userInfoEndpoint(userInfo -> userInfo.userService(accountOAuth2UserService))
                    .successHandler(oauthLoginSuccessHandler)
                    .failureHandler(oauthLoginFailureHandler)
            )
            // 로그아웃: 세션 끊고 JSESSIONID 삭제, 화면 이동은 프론트가 하니까 204만
            .logout(
                logout -> logout
                    .logoutUrl("/api/auth/logout")
                    .logoutSuccessHandler(new HttpStatusReturningLogoutSuccessHandler(HttpStatus.NO_CONTENT))
                    .deleteCookies("JSESSIONID")
            )
            // 이메일 비밀번호 로그인 x
            // 브라우저 기본 로그인 팝업 해제
            .httpBasic(AbstractHttpConfigurer::disable)
            // 스프링 기본 로그인 페이지 해제
            .formLogin(AbstractHttpConfigurer::disable);

        for (ApiSecurityCustomizer customizer : securityCustomizers) {
            customizer.customize(http);
        }

        return http.build();
    }
}
