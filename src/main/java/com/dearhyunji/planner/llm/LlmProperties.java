package com.dearhyunji.planner.llm;

import java.net.URI;
import java.time.Duration;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * OpenAI 호환 Chat Completions 설정. base-url만 바꾸면 OpenAI·SSAFY GMS 등 같은 형식의 공급자를 쓸 수 있다.
 * api-key가 비어 있으면 호출하지 않고, 기능마다 규칙 기반 대체 결과를 쓴다.
 */
@ConfigurationProperties(prefix = "app.llm")
public record LlmProperties(
        URI baseUrl,
        String apiKey,
        String model,
        Duration connectTimeout,
        Duration readTimeout
) {

    public LlmProperties {
        if (baseUrl == null || !"https".equalsIgnoreCase(baseUrl.getScheme())) {
            throw new IllegalArgumentException("app.llm.base-url must be an HTTPS URL");
        }
        if (model == null || model.isBlank()) {
            throw new IllegalArgumentException("app.llm.model is required");
        }
        if (connectTimeout == null || connectTimeout.isZero() || connectTimeout.isNegative()) {
            throw new IllegalArgumentException("app.llm.connect-timeout must be positive");
        }
        if (readTimeout == null || readTimeout.isZero() || readTimeout.isNegative()) {
            throw new IllegalArgumentException("app.llm.read-timeout must be positive");
        }
        apiKey = apiKey == null ? "" : apiKey.strip();
    }

    public boolean configured() {
        return !apiKey.isEmpty();
    }
}
