package com.dearhyunji.planner.llm;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.bind.BindException;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.boot.context.properties.source.MapConfigurationPropertySource;

class LlmPropertiesTest {

    @Test
    void 주소와_모델을_빈_값으로_둬도_기본값으로_뜨고_키가_없으면_호출하지_않는다() {
        LlmProperties properties = bind(Map.of(
                "app.llm.base-url", "", "app.llm.api-key", "", "app.llm.model", " ",
                "app.llm.connect-timeout", "2s", "app.llm.read-timeout", "15s"));

        assertThat(properties.baseUrl()).isEqualTo(LlmProperties.DEFAULT_BASE_URL);
        assertThat(properties.model()).isEqualTo(LlmProperties.DEFAULT_MODEL);
        assertThat(properties.configured()).isFalse();
    }

    @Test
    void HTTPS가_아닌_주소는_기동을_막는다() {
        assertThatThrownBy(() -> bind(Map.of(
                "app.llm.base-url", "http://llm.example.com/v1", "app.llm.model", "m",
                "app.llm.connect-timeout", "2s", "app.llm.read-timeout", "15s")))
                .isInstanceOf(BindException.class)
                .rootCause().hasMessageContaining("HTTPS");
    }

    private static LlmProperties bind(Map<String, String> values) {
        return new Binder(new MapConfigurationPropertySource(values)).bindOrCreate("app.llm", LlmProperties.class);
    }
}
