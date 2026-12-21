package com.dearhyunji.planner.library.service.port;

import java.time.LocalDateTime;
import java.util.Collections;
import java.util.EnumSet;
import java.util.Set;

import com.dearhyunji.planner.library.domain.ClosedDay;
import com.dearhyunji.planner.library.domain.PlaceCategory;

/**
 * AI 추천 후보. 추천 이유는 플래너 본인에게만 보이므로 플래너 내부 메모(memo)를 포함한다.
 * 제안서 칸 snapshot(OwnedPlaceSnapshot)과 달리 게스트에게 가는 데이터가 아니다.
 */
public record RecommendablePlace(
        long libraryPlaceId,
        String name,
        PlaceCategory category,
        String kakaoCategoryName,
        String memo,
        String addressName,
        String roadAddressName,
        Set<ClosedDay> closedDays,
        boolean operatingInfoConfirmed,
        LocalDateTime closedDaysCheckedAt
) {
    public RecommendablePlace {
        closedDays = closedDays.isEmpty()
                ? Set.of()
                : Collections.unmodifiableSet(EnumSet.copyOf(closedDays));
    }
}
