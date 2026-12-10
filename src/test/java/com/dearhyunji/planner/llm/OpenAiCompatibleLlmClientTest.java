package com.dearhyunji.planner.llm;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.jsonPath;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withServerError;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import java.net.URI;
import java.time.Duration;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

class OpenAiCompatibleLlmClientTest {

    private static final String BASE_URL = "https://llm.example.com/v1";

    @Test
    void 지시문과_데이터를_나눠_JSON_모드로_요청하고_답의_내용을_돌려준다() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        OpenAiCompatibleLlmClient client = new OpenAiCompatibleLlmClient(builder, properties("secret-key"));

        server.expect(requestTo(BASE_URL + "/chat/completions"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(header("Authorization", "Bearer secret-key"))
                .andExpect(jsonPath("$.model").value("test-model"))
                .andExpect(jsonPath("$.response_format.type").value("json_object"))
                .andExpect(jsonPath("$.temperature").doesNotExist())
                .andExpect(jsonPath("$.messages[0].role").value("system"))
                .andExpect(jsonPath("$.messages[0].content").value("지시문"))
                .andExpect(jsonPath("$.messages[1].role").value("user"))
                .andExpect(jsonPath("$.messages[1].content").value("{\"data\":1}"))
                .andRespond(withSuccess("""
                        {"id":"x","choices":[{"index":0,"message":{"role":"assistant","content":"{\\"picks\\":[]}"}}]}
                        """, MediaType.APPLICATION_JSON));

        assertThat(client.completeJson("지시문", "{\"data\":1}")).contains("{\"picks\":[]}");
        server.verify();
    }

    @Test
    void 서버_오류나_빈_답이면_예외_없이_빈_값이다() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        OpenAiCompatibleLlmClient client = new OpenAiCompatibleLlmClient(builder, properties("secret-key"));

        server.expect(requestTo(BASE_URL + "/chat/completions")).andRespond(withServerError());
        server.expect(requestTo(BASE_URL + "/chat/completions"))
                .andRespond(withSuccess("{\"choices\":[]}", MediaType.APPLICATION_JSON));

        assertThat(client.completeJson("지시문", "{}")).isEmpty();
        assertThat(client.completeJson("지시문", "{}")).isEmpty();
        server.verify();
    }

    @Test
    void 키가_없으면_호출하지_않는다() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        OpenAiCompatibleLlmClient client = new OpenAiCompatibleLlmClient(builder, properties("  "));

        assertThat(client.completeJson("지시문", "{}")).isEmpty();
        server.verify();
    }

    private static LlmProperties properties(String apiKey) {
        return new LlmProperties(URI.create(BASE_URL), apiKey, "test-model", Duration.ofSeconds(1), Duration.ofSeconds(1));
    }
}
