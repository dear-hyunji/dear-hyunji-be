package com.dearhyunji.planner.llm;

import java.net.http.HttpClient;
import java.util.List;
import java.util.Optional;

import com.fasterxml.jackson.annotation.JsonProperty;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

/** OpenAI 호환 POST {base-url}/chat/completions. JSON 모드(response_format=json_object)로 요청한다. */
@Component
@EnableConfigurationProperties(LlmProperties.class)
public class OpenAiCompatibleLlmClient implements LlmClient {

    private static final Logger log = LoggerFactory.getLogger(OpenAiCompatibleLlmClient.class);
    private static final double TEMPERATURE = 0.3;

    private final LlmProperties properties;
    private final RestClient restClient;

    @Autowired
    public OpenAiCompatibleLlmClient(LlmProperties properties) {
        this(configuredBuilder(properties), properties);
    }

    OpenAiCompatibleLlmClient(RestClient.Builder builder, LlmProperties properties) {
        this.properties = properties;
        this.restClient = builder
                .baseUrl(properties.baseUrl().toString())
                .defaultHeader(HttpHeaders.AUTHORIZATION, "Bearer " + properties.apiKey())
                .build();
    }

    private static RestClient.Builder configuredBuilder(LlmProperties properties) {
        HttpClient httpClient = HttpClient.newBuilder()
                .connectTimeout(properties.connectTimeout())
                .build();
        JdkClientHttpRequestFactory requestFactory = new JdkClientHttpRequestFactory(httpClient);
        requestFactory.setReadTimeout(properties.readTimeout());
        return RestClient.builder().requestFactory(requestFactory);
    }

    @Override
    public Optional<String> completeJson(String systemPrompt, String userData) {
        if (!properties.configured()) {
            return Optional.empty();
        }
        ChatRequest request = new ChatRequest(properties.model(),
                List.of(new Message("system", systemPrompt), new Message("user", userData)),
                new ResponseFormat("json_object"), TEMPERATURE);
        try {
            ChatResponse response = restClient.post()
                    .uri("/chat/completions")
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(request)
                    .retrieve()
                    .body(ChatResponse.class);
            return content(response);
        } catch (RestClientException | IllegalArgumentException failure) {
            // 키·프롬프트가 로그에 남지 않도록 예외 종류와 메시지만 남긴다.
            log.warn("LLM call failed: {}", failure.getClass().getSimpleName());
            return Optional.empty();
        }
    }

    private static Optional<String> content(ChatResponse response) {
        if (response == null || response.choices() == null || response.choices().isEmpty()) {
            return Optional.empty();
        }
        Choice first = response.choices().getFirst();
        if (first == null || first.message() == null || first.message().content() == null
                || first.message().content().isBlank()) {
            return Optional.empty();
        }
        return Optional.of(first.message().content());
    }

    record ChatRequest(
            String model,
            List<Message> messages,
            @JsonProperty("response_format") ResponseFormat responseFormat,
            double temperature) {
    }

    record Message(String role, String content) {
    }

    record ResponseFormat(String type) {
    }

    record ChatResponse(List<Choice> choices) {
    }

    record Choice(Message message) {
    }
}
