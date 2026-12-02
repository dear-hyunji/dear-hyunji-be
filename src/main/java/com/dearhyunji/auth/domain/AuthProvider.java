package com.dearhyunji.auth.domain;

import java.util.Arrays;
import java.util.Locale;
import java.util.Optional;

// 지원하는 소셜 로그인 제공자. DB provider 칼럼 CHECK와 값이 같아야 한다.
public enum AuthProvider {
    GOOGLE,
    NAVER;

    // yml 등록 ID(google, naver)를 enum으로. 모르는 값이면 빈 값 → 호출한 쪽에서 404·로그인 실패 처리.
    public static Optional<AuthProvider> fromRegistrationId(String registrationId) {
        if (registrationId == null) {
            return Optional.empty();
        }
        String normalized = registrationId.toUpperCase(Locale.ROOT);
        return Arrays.stream(values())
                .filter(provider -> provider.name().equals(normalized))
                .findFirst();
    }
}
