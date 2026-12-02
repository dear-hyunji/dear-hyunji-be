package com.dearhyunji.auth.security;

import java.net.URI;
import java.net.URISyntaxException;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.stereotype.Component;

@Component
@EnableConfigurationProperties(LoginRedirectProperties.class)
public class LoginRedirectPolicy {

    private final List<String> allowedOrigins;

    public LoginRedirectPolicy(LoginRedirectProperties properties) {
        this.allowedOrigins = properties.allowedRedirectOrigins().stream()
                .map(LoginRedirectPolicy::origin)
                .peek(origin -> {
                    if (origin == null) {
                        throw new IllegalArgumentException("invalid redirect origin in app.auth.allowed-redirect-origins");
                    }
                })
                .toList();
    }

    public String defaultTarget() {
        return allowedOrigins.getFirst() + "/";
    }

    public String resolve(String requested) {
        if (requested == null || requested.isBlank()) {
            return defaultTarget();
        }
        URI uri = parse(requested);
        if (uri == null || uri.getRawUserInfo() != null || uri.getRawFragment() != null) {
            return defaultTarget();
        }
        String origin = origin(uri);
        if (origin == null || !allowedOrigins.contains(origin)) {
            return defaultTarget();
        }
        return uri.toString();
    }

    public String loginErrorTarget(String target, String errorCode) {
        URI uri = Objects.requireNonNull(parse(target));
        return origin(uri) + "/login?error=" + errorCode;
    }

    private static String origin(String value) {
        URI uri = parse(value);
        return uri == null ? null : origin(uri);
    }

    private static String origin(URI uri) {
        String scheme = uri.getScheme();
        String host = uri.getHost();
        if (scheme == null || host == null) {
            return null;
        }
        String normalizedScheme = scheme.toLowerCase(Locale.ROOT);
        if (!normalizedScheme.equals("http") && !normalizedScheme.equals("https")) {
            return null;
        }
        int port = uri.getPort();
        return normalizedScheme + "://" + host.toLowerCase(Locale.ROOT) + (port == -1 ? "" : ":" + port);
    }

    private static URI parse(String value) {
        try {
            return new URI(value);
        } catch (URISyntaxException e) {
            return null;
        }
    }
}
