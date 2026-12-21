package com.dearhyunji.auth.security;

import java.net.URI;
import java.net.URISyntaxException;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.stereotype.Component;

// 로그인 후 이동 주소 검증. 아무 주소로나 보내면 피싱 사이트로 넘기는 오픈 리다이렉트가 된다.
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

    // 허용 목록 첫 번째 = 기본 이동 주소(현지에게 5173).
    public String defaultTarget() {
        return allowedOrigins.getFirst() + "/";
    }

    public String resolve(String requested) {
        if (requested == null || requested.isBlank()) {
            return defaultTarget();
        }
        URI uri = parse(requested);
        // user@host, #fragment는 주소를 속이는 데 쓰이니 거부.
        if (uri == null || uri.getRawUserInfo() != null || uri.getRawFragment() != null) {
            return defaultTarget();
        }
        String origin = origin(uri);
        // scheme·host·port가 허용 목록과 정확히 같을 때만 통과.
        if (origin == null || !allowedOrigins.contains(origin)) {
            return defaultTarget();
        }
        return uri.toString();
    }

    // 실패도 JSON이 아니라 같은 프론트의 /login?error=코드 로 보낸다.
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
        // javascript: 같은 주소 차단.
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
