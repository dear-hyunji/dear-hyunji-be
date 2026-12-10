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

    public static final URI DEFAULT_BASE_URL = URI.create("https://api.openai.com/v1");
    public static final String DEFAULT_MODEL = "gpt-6-luna";

    /** LLM_BASE_URL=, LLM_MODEL= 처럼 환경 변수를 빈 값으로 두면 yml 기본값 대신 빈 값이 들어오므로 여기서 기본값으로 바꾼다. */
    public LlmProperties {
        if (baseUrl == null || baseUrl.toString().isBlank()) {
            baseUrl = DEFAULT_BASE_URL;
        }
        if (!"https".equalsIgnoreCase(baseUrl.getScheme())) {
            throw new IllegalArgumentException("app.llm.base-url must be an HTTPS URL");
        }
        model = model == null || model.isBlank() ? DEFAULT_MODEL : model.strip();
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
