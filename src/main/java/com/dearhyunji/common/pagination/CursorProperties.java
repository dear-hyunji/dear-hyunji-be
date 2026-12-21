package com.dearhyunji.common.pagination;

import org.springframework.boot.context.properties.ConfigurationProperties;

// cursor 서명 키(CURSOR_SECRET). 짧으면 위조가 쉬워져서 32자 미만이면 서버 시작 때 실패.
@ConfigurationProperties(prefix = "app.cursor")
public record CursorProperties(String secret) {

    public CursorProperties {
        if (secret == null || secret.length() < 32) {
            throw new IllegalArgumentException("app.cursor.secret must be at least 32 characters");
        }
    }
}
