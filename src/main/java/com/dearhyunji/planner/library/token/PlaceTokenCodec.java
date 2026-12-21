package com.dearhyunji.planner.library.token;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.time.Clock;
import java.time.Instant;
import java.util.Base64;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.stereotype.Component;

import com.dearhyunji.common.exception.ApiException;
import com.dearhyunji.planner.library.client.KakaoPlaceSnapshot;
import com.dearhyunji.planner.library.service.port.PlaceSelectionVerifier;

@Component
@EnableConfigurationProperties(PlaceTokenProperties.class)
public class PlaceTokenCodec implements PlaceSelectionVerifier {

    private static final String VERSION = "v1";
    private static final String ALGORITHM = "HmacSHA256";

    private final ObjectMapper objectMapper;
    private final SecretKeySpec key;
    private final PlaceTokenProperties properties;
    private final Clock clock;

    public PlaceTokenCodec(ObjectMapper objectMapper, PlaceTokenProperties properties, Clock clock) {
        this.objectMapper = objectMapper;
        this.key = new SecretKeySpec(properties.secret().getBytes(StandardCharsets.UTF_8), ALGORITHM);
        this.properties = properties;
        this.clock = clock;
    }

    public String issue(KakaoPlaceSnapshot place) {
        Instant issuedAt = clock.instant();
        PlaceTokenPayload payload = new PlaceTokenPayload(
                VERSION, place, issuedAt, issuedAt.plus(properties.ttl()));
        try {
            byte[] body = objectMapper.writeValueAsBytes(payload);
            return base64(body) + "." + base64(sign(body));
        } catch (JacksonException exception) {
            throw new IllegalStateException("place token encoding failed", exception);
        }
    }

    @Override
    public KakaoPlaceSnapshot verify(String placeToken) {
        if (placeToken == null || placeToken.isBlank()) {
            throw invalid();
        }
        try {
            String[] parts = placeToken.split("\\.", -1);
            if (parts.length != 2) {
                throw invalid();
            }
            byte[] body = Base64.getUrlDecoder().decode(parts[0]);
            byte[] signature = Base64.getUrlDecoder().decode(parts[1]);
            if (!MessageDigest.isEqual(sign(body), signature)) {
                throw invalid();
            }
            PlaceTokenPayload payload = objectMapper.readValue(body, PlaceTokenPayload.class);
            validatePayload(payload);
            return payload.place();
        } catch (ApiException exception) {
            throw exception;
        } catch (IllegalArgumentException | JacksonException exception) {
            throw invalid();
        }
    }

    private void validatePayload(PlaceTokenPayload payload) {
        if (payload == null || !VERSION.equals(payload.version()) || payload.place() == null
                || payload.issuedAt() == null || payload.expiresAt() == null
                || payload.expiresAt().isBefore(payload.issuedAt())
                || payload.issuedAt().isAfter(clock.instant().plusSeconds(5))) {
            throw invalid();
        }
        if (!clock.instant().isBefore(payload.expiresAt())) {
            throw new ApiException(PlaceTokenErrorCode.PLACE_TOKEN_EXPIRED);
        }
    }

    private byte[] sign(byte[] body) {
        try {
            Mac mac = Mac.getInstance(ALGORITHM);
            mac.init(key);
            return mac.doFinal(body);
        } catch (GeneralSecurityException exception) {
            throw new IllegalStateException("place token signing failed", exception);
        }
    }

    private static String base64(byte[] value) {
        return Base64.getUrlEncoder().withoutPadding().encodeToString(value);
    }

    private static ApiException invalid() {
        return new ApiException(PlaceTokenErrorCode.INVALID_PLACE_TOKEN);
    }

    private record PlaceTokenPayload(
            String version,
            KakaoPlaceSnapshot place,
            Instant issuedAt,
            Instant expiresAt
    ) {
    }
}
