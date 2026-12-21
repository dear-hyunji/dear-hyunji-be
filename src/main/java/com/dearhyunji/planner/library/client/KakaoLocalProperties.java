package com.dearhyunji.planner.library.client;

import java.net.URI;
import java.time.Duration;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "app.kakao.local")
public record KakaoLocalProperties(
        URI baseUrl,
        String restApiKey,
        Duration connectTimeout,
        Duration readTimeout
) {

    public KakaoLocalProperties {
        if (baseUrl == null || !"https".equalsIgnoreCase(baseUrl.getScheme())) {
            throw new IllegalArgumentException("app.kakao.local.base-url must be an HTTPS URL");
        }
        if (restApiKey == null || restApiKey.isBlank()) {
            throw new IllegalArgumentException("app.kakao.local.rest-api-key is required");
        }
        if (connectTimeout == null || connectTimeout.isZero() || connectTimeout.isNegative()) {
            throw new IllegalArgumentException("app.kakao.local.connect-timeout must be positive");
        }
        if (readTimeout == null || readTimeout.isZero() || readTimeout.isNegative()) {
            throw new IllegalArgumentException("app.kakao.local.read-timeout must be positive");
        }
    }
}
