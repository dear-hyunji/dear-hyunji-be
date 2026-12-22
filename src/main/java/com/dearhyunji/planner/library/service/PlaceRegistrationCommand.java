package com.dearhyunji.planner.library.service;

import java.math.BigDecimal;
import java.util.Map;
import java.util.Set;

import com.dearhyunji.planner.library.domain.ClosedDay;
import com.dearhyunji.planner.library.domain.OpeningHours;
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
        Map<ClosedDay, OpeningHours> openingHours,
        boolean operatingInfoConfirmed
) {
    public PlaceRegistrationCommand {
        closedDays = closedDays == null ? Set.of() : Set.copyOf(closedDays);
        openingHours = openingHours == null ? Map.of() : Map.copyOf(openingHours);
    }

    public PlaceRegistrationCommand(String kakaoPlaceId, String name, PlaceCategory category, String kakaoCategoryName,
            String phone, String addressName, String roadAddressName, BigDecimal longitude, BigDecimal latitude,
            String placeUrl, String memo, Set<ClosedDay> closedDays, boolean operatingInfoConfirmed) {
        this(kakaoPlaceId, name, category, kakaoCategoryName, phone, addressName, roadAddressName, longitude, latitude,
                placeUrl, memo, closedDays, Map.of(), operatingInfoConfirmed);
    }
}
