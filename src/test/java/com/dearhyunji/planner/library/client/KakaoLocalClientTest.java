package com.dearhyunji.planner.library.client;

import java.net.URI;
import java.time.Duration;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import com.dearhyunji.common.exception.ApiException;
import com.dearhyunji.planner.library.domain.PlaceCategory;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.queryParam;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withServerError;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class KakaoLocalClientTest {

    private static final String BASE_URL = "https://dapi.kakao.com";

    @Test
    void searchesPlacesAndExcludesUnsupportedCategories() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        KakaoLocalClient client = new KakaoLocalClient(
                builder, properties());

        server.expect(requestTo(org.hamcrest.Matchers.startsWith(BASE_URL + "/v2/local/search/keyword.json")))
                .andExpect(method(HttpMethod.GET))
                .andExpect(header("Authorization", "KakaoAK rest-key"))
                .andExpect(queryParam("page", "1"))
                .andExpect(queryParam("size", "15"))
                .andRespond(withSuccess("""
                        {
                          "meta": {"is_end": true},
                          "documents": [
                            {
                              "id": "123", "place_name": "바다 카페",
                              "category_name": "음식점 > 카페", "category_group_code": "CE7",
                              "phone": "033-000-0000", "address_name": "강원 강릉시",
                              "road_address_name": "강원 강릉시 해안로 1",
                              "x": "128.9001", "y": "37.7001",
                              "place_url": "https://place.map.kakao.com/123"
                            },
                            {
                              "id": "456", "place_name": "강릉역",
                              "category_name": "교통 > 철도역", "category_group_code": "SW8",
                              "address_name": "강원 강릉시", "x": "128.8", "y": "37.7",
                              "place_url": "https://place.map.kakao.com/456"
                            }
                          ]
                        }
                        """, MediaType.APPLICATION_JSON));

        KakaoPlaceSearchResult result = client.search(" 강릉 카페 ", 1, 15);

        assertThat(result.page()).isEqualTo(1);
        assertThat(result.isEnd()).isTrue();
        assertThat(result.items()).singleElement().satisfies(place -> {
            assertThat(place.kakaoPlaceId()).isEqualTo("123");
            assertThat(place.category()).isEqualTo(PlaceCategory.CAFE);
            assertThat(place.longitude()).isEqualByComparingTo("128.9001");
            assertThat(place.latitude()).isEqualByComparingTo("37.7001");
        });
        server.verify();
    }

    @Test
    void rejectsInvalidSearchParametersBeforeCallingKakao() {
        KakaoLocalClient client = new KakaoLocalClient(
                RestClient.builder(), properties());

        assertThatThrownBy(() -> client.search(" ", 1, 15))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> client.search("카페", 0, 15))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> client.search("카페", 1, 16))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void mapsKakaoServerFailureToUnavailableError() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        KakaoLocalClient client = new KakaoLocalClient(
                builder, properties());
        server.expect(requestTo(org.hamcrest.Matchers.startsWith(BASE_URL)))
                .andRespond(withServerError());

        assertThatThrownBy(() -> client.search("카페", 1, 15))
                .isInstanceOfSatisfying(ApiException.class, exception ->
                        assertThat(exception.errorCode())
                                .isEqualTo(KakaoPlaceApiErrorCode.KAKAO_PLACE_API_UNAVAILABLE));
        server.verify();
    }

    private static KakaoLocalProperties properties() {
        return new KakaoLocalProperties(
                URI.create(BASE_URL), "rest-key", Duration.ofSeconds(2), Duration.ofSeconds(3));
    }
}
