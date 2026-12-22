package com.dearhyunji.planner.library.service;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Map;
import java.util.Set;

import com.dearhyunji.planner.library.domain.ClosedDay;
import com.dearhyunji.planner.library.domain.ClosedDaysSource;
import com.dearhyunji.planner.library.domain.LibraryPlaceStatus;
import com.dearhyunji.planner.library.domain.OpeningHours;
import com.dearhyunji.planner.library.domain.PlaceCategory;
import com.dearhyunji.planner.library.domain.PlaceLibraryItem;
import com.dearhyunji.planner.library.domain.PlaceVerificationStatus;

public record PlaceLibrarySnapshot(
        long id,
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
        ClosedDaysSource closedDaysSource,
        LocalDateTime closedDaysCheckedAt,
        LibraryPlaceStatus status,
        PlaceVerificationStatus verificationStatus,
        LocalDateTime publicDataCheckedAt,
        LocalDateTime archivedAt,
        long version
) {
    public static PlaceLibrarySnapshot from(PlaceLibraryItem item) {
        return new PlaceLibrarySnapshot(
                item.getId(),
                item.getKakaoPlaceId(),
                item.getName(),
                item.getCategory(),
                item.getKakaoCategoryName(),
                item.getPhone(),
                item.getAddressName(),
                item.getRoadAddressName(),
                item.getLongitude(),
                item.getLatitude(),
                item.getPlaceUrl(),
                item.getMemo(),
                item.getClosedDays(),
                item.getOpeningHours(),
                item.getClosedDaysSource(),
                item.getClosedDaysCheckedAt(),
                item.getStatus(),
                item.getVerificationStatus(),
                item.getPublicDataCheckedAt(),
                item.getArchivedAt(),
                item.getVersion());
    }
}
