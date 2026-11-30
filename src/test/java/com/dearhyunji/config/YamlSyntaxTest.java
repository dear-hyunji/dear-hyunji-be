package com.dearhyunji.config;

import static org.assertj.core.api.Assertions.assertThatCode;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.yaml.snakeyaml.Yaml;

class YamlSyntaxTest {

    @ParameterizedTest
    @ValueSource(strings = {
            "docker-compose.yml",
            ".github/workflows/ci.yml",
            "src/main/resources/application.yml",
            "src/main/resources/application-local.yml",
            "src/test/resources/application-test.yml"
    })
    void yamlFileIsReadable(String file) {
        assertThatCode(() -> parse(file)).doesNotThrowAnyException();
    }

    private void parse(String file) throws IOException {
        try (InputStream input = Files.newInputStream(Path.of(file))) {
            new Yaml().loadAll(input).forEach(document -> {
                // Consume every document so syntax errors cannot remain lazy.
            });
        }
    }
}
