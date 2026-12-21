package com.dearhyunji.common.config;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.SecurityScheme;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springdoc.core.models.GroupedOpenApi;

@Configuration(proxyBeanMethods = false)
public class OpenApiConfig {

    public static final String SESSION_COOKIE_SCHEME = "sessionCookie";
    public static final String CSRF_HEADER_SCHEME = "csrfHeader";

    @Bean
    OpenAPI dearHyunjiOpenApi() {
        return new OpenAPI()
                .info(new Info()
                        .title("Dear Hyunji API")
                        .description("Guest와 Planner 프론트엔드가 함께 사용하는 백엔드 API")
                        .version("v1"))
                .components(new Components()
                        .addSecuritySchemes(SESSION_COOKIE_SCHEME, new SecurityScheme()
                                .type(SecurityScheme.Type.APIKEY)
                                .in(SecurityScheme.In.COOKIE)
                                .name("JSESSIONID")
                                .description("로그인 세션 쿠키"))
                        .addSecuritySchemes(CSRF_HEADER_SCHEME, new SecurityScheme()
                                .type(SecurityScheme.Type.APIKEY)
                                .in(SecurityScheme.In.HEADER)
                                .name("X-XSRF-TOKEN")
                                .description("POST·PUT·PATCH·DELETE 요청에 사용하는 CSRF 토큰")));
    }

    @Bean
    GroupedOpenApi commonApi() {
        return GroupedOpenApi.builder()
                .group("common")
                .packagesToScan(
                        "com.dearhyunji.common",
                        "com.dearhyunji.auth",
                        "com.dearhyunji.member",
                        "com.dearhyunji.region")
                .build();
    }

    @Bean
    GroupedOpenApi guestApi() {
        return GroupedOpenApi.builder()
                .group("guest")
                .packagesToScan("com.dearhyunji.guest")
                .build();
    }

    @Bean
    GroupedOpenApi plannerApi() {
        return GroupedOpenApi.builder()
                .group("planner")
                .packagesToScan("com.dearhyunji.planner")
                .build();
    }
}
