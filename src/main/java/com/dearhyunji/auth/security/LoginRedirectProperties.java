package com.dearhyunji.auth.security;

import java.util.List;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "app.auth")
public record LoginRedirectProperties(List<String> allowedRedirectOrigins) {

    public LoginRedirectProperties {
        if (allowedRedirectOrigins == null || allowedRedirectOrigins.isEmpty()) {
            throw new IllegalArgumentException("app.auth.allowed-redirect-origins must not be empty");
        }
        allowedRedirectOrigins = List.copyOf(allowedRedirectOrigins);
    }
}
