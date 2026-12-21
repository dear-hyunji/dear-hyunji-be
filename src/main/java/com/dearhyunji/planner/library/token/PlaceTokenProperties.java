package com.dearhyunji.planner.library.token;

import java.time.Duration;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "app.place-token")
public record PlaceTokenProperties(String secret, Duration ttl) {

    public PlaceTokenProperties {
        if (secret == null || secret.length() < 32) {
            throw new IllegalArgumentException("app.place-token.secret must be at least 32 characters");
        }
        if (ttl == null || ttl.isZero() || ttl.isNegative() || ttl.compareTo(Duration.ofHours(1)) > 0) {
            throw new IllegalArgumentException("app.place-token.ttl must be positive and at most 1 hour");
        }
    }
}
