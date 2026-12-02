package com.dearhyunji.auth.domain;

import java.util.Arrays;
import java.util.Locale;
import java.util.Optional;

public enum AuthProvider {
    GOOGLE,
    NAVER;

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
