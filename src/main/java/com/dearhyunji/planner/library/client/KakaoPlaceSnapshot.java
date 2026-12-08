package com.dearhyunji.planner.library.client;

import java.math.BigDecimal;

import com.dearhyunji.planner.library.domain.PlaceCategory;

public record KakaoPlaceSnapshot(
        String kakaoPlaceId,
        String name,
        PlaceCategory category,
        String kakaoCategoryName,
        String phone,
        String addressName,
        String roadAddressName,
        BigDecimal longitude,
        BigDecimal latitude,
        String placeUrl
) {
}
