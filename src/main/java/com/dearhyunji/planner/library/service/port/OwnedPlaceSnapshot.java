package com.dearhyunji.planner.library.service.port;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Collections;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.Map;
import java.util.Set;

import com.dearhyunji.planner.library.domain.ClosedDay;
import com.dearhyunji.planner.library.domain.ClosedDaysSource;
import com.dearhyunji.planner.library.domain.LibraryPlaceStatus;
import com.dearhyunji.planner.library.domain.OpeningHours;
import com.dearhyunji.planner.library.domain.PlaceCategory;
import com.dearhyunji.planner.library.domain.PlaceVerificationStatus;

/** 제안서 칸에 복사할 장소함 장소 snapshot. 플래너 내부 메모(memo)는 의도적으로 뺐다. */
public record OwnedPlaceSnapshot(
        long libraryPlaceId,
        String kakaoPlaceId,
        String name,
        PlaceCategory category,
        String addressName,
        String roadAddressName,
        BigDecimal longitude,
        BigDecimal latitude,
        String phone,
        String placeUrl,
        Set<ClosedDay> closedDays,
        ClosedDaysSource closedDaysSource,
        LocalDateTime closedDaysCheckedAt,
        LibraryPlaceStatus status,
        PlaceVerificationStatus verificationStatus,
        LocalDateTime publicDataCheckedAt,
        /** 요일별 영업 시간. 없는 요일은 모름. */
        Map<ClosedDay, OpeningHours> openingHours
) {
    public OwnedPlaceSnapshot(long libraryPlaceId, String kakaoPlaceId, String name, PlaceCategory category,
            String addressName, String roadAddressName, BigDecimal longitude, BigDecimal latitude, String phone,
            String placeUrl, Set<ClosedDay> closedDays, ClosedDaysSource closedDaysSource,
            LocalDateTime closedDaysCheckedAt, LibraryPlaceStatus status, PlaceVerificationStatus verificationStatus,
            LocalDateTime publicDataCheckedAt) {
        this(libraryPlaceId, kakaoPlaceId, name, category, addressName, roadAddressName, longitude, latitude, phone,
                placeUrl, closedDays, closedDaysSource, closedDaysCheckedAt, status, verificationStatus,
                publicDataCheckedAt, Map.of());
    }

    public OwnedPlaceSnapshot {
        // 월~일 순서를 유지한 읽기 전용 사본. 영속성 컬렉션을 트랜잭션 밖으로 넘기지 않는다.
        closedDays = closedDays.isEmpty()
                ? Set.of()
                : Collections.unmodifiableSet(EnumSet.copyOf(closedDays));
        openingHours = openingHours == null || openingHours.isEmpty()
                ? Map.of()
                : Collections.unmodifiableMap(new EnumMap<>(openingHours));
    }
}
