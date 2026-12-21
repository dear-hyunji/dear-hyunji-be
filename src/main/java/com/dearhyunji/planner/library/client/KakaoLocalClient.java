package com.dearhyunji.planner.library.client;

import java.net.SocketTimeoutException;
import java.net.http.HttpClient;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;

import com.fasterxml.jackson.annotation.JsonProperty;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

import com.dearhyunji.common.exception.ApiException;
import com.dearhyunji.planner.library.domain.PlaceCategory;

@Component
@EnableConfigurationProperties(KakaoLocalProperties.class)
public class KakaoLocalClient {

    public static final int MIN_PAGE = 1;
    public static final int MAX_PAGE = 45;
    public static final int MIN_SIZE = 1;
    public static final int MAX_SIZE = 15;

    // place_library_items 컬럼 길이 (V20261207090000__create_place_library.sql)
    private static final int MAX_KAKAO_ID_LENGTH = 50;
    private static final int MAX_NAME_LENGTH = 200;
    private static final int MAX_PHONE_LENGTH = 30;
    private static final int MAX_ADDRESS_LENGTH = 255;
    private static final int MAX_PLACE_URL_LENGTH = 500;

    private final RestClient restClient;

    @Autowired
    public KakaoLocalClient(KakaoLocalProperties properties) {
        this(configuredBuilder(properties), properties);
    }

    KakaoLocalClient(RestClient.Builder builder, KakaoLocalProperties properties) {
        this.restClient = builder
                .baseUrl(properties.baseUrl().toString())
                .defaultHeader(HttpHeaders.AUTHORIZATION, "KakaoAK " + properties.restApiKey())
                .build();
    }

    private static RestClient.Builder configuredBuilder(KakaoLocalProperties properties) {
        HttpClient httpClient = HttpClient.newBuilder()
                .connectTimeout(properties.connectTimeout())
                .build();
        JdkClientHttpRequestFactory requestFactory = new JdkClientHttpRequestFactory(httpClient);
        requestFactory.setReadTimeout(properties.readTimeout());
        return RestClient.builder().requestFactory(requestFactory);
    }

    public KakaoPlaceSearchResult search(String query, int page, int size) {
        validate(query, page, size);
        try {
            KakaoSearchResponse response = restClient.get()
                    .uri(uriBuilder -> uriBuilder
                            .path("/v2/local/search/keyword.json")
                            .queryParam("query", query.strip())
                            .queryParam("page", page)
                            .queryParam("size", size)
                            .build())
                    .retrieve()
                    .body(KakaoSearchResponse.class);
            if (response == null || response.meta() == null || response.documents() == null) {
                throw apiError();
            }
            List<KakaoPlaceSnapshot> items = response.documents().stream()
                    .map(KakaoDocument::toSnapshot)
                    .flatMap(Optional::stream)
                    .toList();
            return new KakaoPlaceSearchResult(items, page, response.meta().isEnd());
        } catch (ApiException exception) {
            throw exception;
        } catch (ResourceAccessException exception) {
            if (hasTimeoutCause(exception)) {
                throw new ApiException(KakaoPlaceApiErrorCode.KAKAO_PLACE_API_TIMEOUT);
            }
            throw new ApiException(KakaoPlaceApiErrorCode.KAKAO_PLACE_API_UNAVAILABLE);
        } catch (RestClientResponseException exception) {
            HttpStatusCode status = exception.getStatusCode();
            if (status.is5xxServerError()) {
                throw new ApiException(KakaoPlaceApiErrorCode.KAKAO_PLACE_API_UNAVAILABLE);
            }
            throw apiError();
        } catch (RuntimeException exception) {
            throw apiError();
        }
    }

    private static void validate(String query, int page, int size) {
        if (query == null || query.isBlank()) {
            throw new IllegalArgumentException("query is required");
        }
        if (page < MIN_PAGE || page > MAX_PAGE) {
            throw new IllegalArgumentException("page must be between 1 and 45");
        }
        if (size < MIN_SIZE || size > MAX_SIZE) {
            throw new IllegalArgumentException("size must be between 1 and 15");
        }
    }

    private static boolean hasTimeoutCause(Throwable throwable) {
        Throwable current = throwable;
        while (current != null) {
            if (current instanceof SocketTimeoutException) {
                return true;
            }
            current = current.getCause();
        }
        return false;
    }

    private static ApiException apiError() {
        return new ApiException(KakaoPlaceApiErrorCode.KAKAO_PLACE_API_ERROR);
    }

    private record KakaoSearchResponse(KakaoMeta meta, List<KakaoDocument> documents) {
    }

    private record KakaoMeta(@JsonProperty("is_end") boolean isEnd) {
    }

    private record KakaoDocument(
            String id,
            @JsonProperty("place_name") String placeName,
            @JsonProperty("category_name") String categoryName,
            @JsonProperty("category_group_code") String categoryGroupCode,
            String phone,
            @JsonProperty("address_name") String addressName,
            @JsonProperty("road_address_name") String roadAddressName,
            java.math.BigDecimal x,
            java.math.BigDecimal y,
            @JsonProperty("place_url") String placeUrl
    ) {
        Optional<KakaoPlaceSnapshot> toSnapshot() {
            Optional<PlaceCategory> category = category(categoryGroupCode, categoryName);
            if (category.isEmpty()
                    || isBlank(id) || isBlank(placeName) || isBlank(categoryName)
                    || isBlank(addressName) || x == null || y == null || isBlank(placeUrl)) {
                return Optional.empty();
            }
            // 토큰을 발급한 결과는 그대로 등록할 수 있어야 하므로 place_library_items 컬럼 한도를 넘는 결과는 검색에서 뺀다.
            if (id.length() > MAX_KAKAO_ID_LENGTH || placeName.length() > MAX_NAME_LENGTH
                    || categoryName.length() > MAX_ADDRESS_LENGTH
                    || (!isBlank(phone) && phone.length() > MAX_PHONE_LENGTH)
                    || addressName.length() > MAX_ADDRESS_LENGTH
                    || (!isBlank(roadAddressName) && roadAddressName.length() > MAX_ADDRESS_LENGTH)
                    || placeUrl.length() > MAX_PLACE_URL_LENGTH
                    || !isWithin(x, 180) || !isWithin(y, 90)) {
                return Optional.empty();
            }
            return Optional.of(new KakaoPlaceSnapshot(
                    id,
                    placeName,
                    category.get(),
                    categoryName,
                    blankToNull(phone),
                    addressName,
                    blankToNull(roadAddressName),
                    x,
                    y,
                    placeUrl));
        }
    }

    private static Optional<PlaceCategory> category(String groupCode, String categoryName) {
        String code = Objects.toString(groupCode, "").toUpperCase(Locale.ROOT);
        return switch (code) {
            case "FD6" -> Optional.of(PlaceCategory.RESTAURANT);
            case "CE7" -> Optional.of(PlaceCategory.CAFE);
            case "AD5" -> Optional.of(PlaceCategory.ACCOMMODATION);
            case "AT4", "CT1" -> Optional.of(PlaceCategory.ATTRACTION);
            case "MT1", "CS2" -> Optional.of(PlaceCategory.SHOPPING);
            default -> categoryByName(categoryName);
        };
    }

    private static Optional<PlaceCategory> categoryByName(String categoryName) {
        String name = Objects.toString(categoryName, "");
        if (name.contains("카페")) {
            return Optional.of(PlaceCategory.CAFE);
        }
        if (name.contains("음식점")) {
            return Optional.of(PlaceCategory.RESTAURANT);
        }
        if (name.contains("숙박")) {
            return Optional.of(PlaceCategory.ACCOMMODATION);
        }
        if (name.contains("스포츠") || name.contains("레저")) {
            return Optional.of(PlaceCategory.ACTIVITY);
        }
        if (name.contains("관광") || name.contains("문화") || name.contains("여행")) {
            return Optional.of(PlaceCategory.ATTRACTION);
        }
        if (name.contains("쇼핑") || name.contains("마트") || name.contains("백화점")) {
            return Optional.of(PlaceCategory.SHOPPING);
        }
        return Optional.empty();
    }

    private static boolean isWithin(java.math.BigDecimal coordinate, int limit) {
        return coordinate.abs().compareTo(java.math.BigDecimal.valueOf(limit)) <= 0;
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }

    private static String blankToNull(String value) {
        return isBlank(value) ? null : value;
    }
}
