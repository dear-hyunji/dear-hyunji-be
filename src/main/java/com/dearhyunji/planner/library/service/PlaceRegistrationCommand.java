package com.dearhyunji.planner.library.service;

import java.math.BigDecimal;
import java.util.Set;

import com.dearhyunji.planner.library.domain.ClosedDay;
import com.dearhyunji.planner.library.domain.PlaceCategory;

public record PlaceRegistrationCommand(
        String kakaoPlaceId,
        String name,
        PlaceCategory category,
        String kakaoCategoryName,
        String phone,
        String addressName,
        String roadAddressName,
        BigDecimal longitude,
        BigDecimal latitude,
        String placeUrl,
        String memo,
        Set<ClosedDay> closedDays,
        boolean operatingInfoConfirmed
) {
    public PlaceRegistrationCommand {
        closedDays = closedDays == null ? Set.of() : Set.copyOf(closedDays);
    }
}
