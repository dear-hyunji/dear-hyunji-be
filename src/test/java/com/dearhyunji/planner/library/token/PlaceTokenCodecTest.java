package com.dearhyunji.planner.library.token;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;

import org.junit.jupiter.api.Test;

import com.dearhyunji.common.exception.ApiException;
import com.dearhyunji.planner.library.client.KakaoPlaceSnapshot;
import com.dearhyunji.planner.library.domain.PlaceCategory;

import tools.jackson.databind.json.JsonMapper;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class PlaceTokenCodecTest {

    private static final Instant ISSUED_AT = Instant.parse("2026-12-07T01:00:00Z");
    private static final String SECRET = "place-token-test-secret-at-least-32-characters";

    @Test
    void issuesAndVerifiesAPlaceSnapshot() {
        PlaceTokenCodec codec = codec(ISSUED_AT, SECRET);
        KakaoPlaceSnapshot place = place();

        String token = codec.issue(place);

        assertThat(token).contains(".");
        assertThat(codec.verify(token)).isEqualTo(place);
    }

    @Test
    void rejectsATamperedToken() {
        PlaceTokenCodec codec = codec(ISSUED_AT, SECRET);
        String token = codec.issue(place());
        String tampered = (token.charAt(0) == 'A' ? "B" : "A") + token.substring(1);

        assertError(codec, tampered, PlaceTokenErrorCode.INVALID_PLACE_TOKEN);
    }

    @Test
    void rejectsATokenSignedWithAnotherSecret() {
        String token = codec(ISSUED_AT, SECRET).issue(place());
        PlaceTokenCodec anotherCodec = codec(
                ISSUED_AT, "another-place-token-secret-at-least-32-chars");

        assertError(anotherCodec, token, PlaceTokenErrorCode.INVALID_PLACE_TOKEN);
    }

    @Test
    void rejectsAnExpiredToken() {
        String token = codec(ISSUED_AT, SECRET).issue(place());
        PlaceTokenCodec afterTenMinutes = codec(ISSUED_AT.plus(Duration.ofMinutes(10)), SECRET);

        assertError(afterTenMinutes, token, PlaceTokenErrorCode.PLACE_TOKEN_EXPIRED);
    }

    @Test
    void rejectsMalformedOrMissingTokens() {
        PlaceTokenCodec codec = codec(ISSUED_AT, SECRET);

        assertError(codec, null, PlaceTokenErrorCode.INVALID_PLACE_TOKEN);
        assertError(codec, "not-a-token", PlaceTokenErrorCode.INVALID_PLACE_TOKEN);
    }

    private static PlaceTokenCodec codec(Instant now, String secret) {
        JsonMapper mapper = JsonMapper.builder().findAndAddModules().build();
        PlaceTokenProperties properties = new PlaceTokenProperties(secret, Duration.ofMinutes(10));
        return new PlaceTokenCodec(mapper, properties, Clock.fixed(now, ZoneOffset.UTC));
    }

    private static KakaoPlaceSnapshot place() {
        return new KakaoPlaceSnapshot(
                "123", "바다 카페", PlaceCategory.CAFE, "음식점 > 카페", "033-000-0000",
                "강원 강릉시", "강원 강릉시 해안로 1",
                new BigDecimal("128.9001"), new BigDecimal("37.7001"),
                "https://place.map.kakao.com/123");
    }

    private static void assertError(
            PlaceTokenCodec codec, String token, PlaceTokenErrorCode expectedError) {
        assertThatThrownBy(() -> codec.verify(token))
                .isInstanceOfSatisfying(ApiException.class, exception ->
                        assertThat(exception.errorCode()).isEqualTo(expectedError));
    }
}
