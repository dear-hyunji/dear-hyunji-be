package com.dearhyunji.planner.proposal.service.port;

import java.math.BigDecimal;

import com.dearhyunji.planner.library.domain.PlaceCategory;

/**
 * 제출 당시 칸 장소 snapshot.
 *
 * @param requestId 의뢰서 ID
 * @param note      게스트에게 보이는 추천 문구. 장소함의 플래너 내부 메모가 아니다
 */
public record SlotPlace(
        long slotId,
        long proposalId,
        long requestId,
        boolean blind,
        String name,
        PlaceCategory category,
        String addressName,
        String roadAddressName,
        BigDecimal latitude,
        BigDecimal longitude,
        String phone,
        String placeUrl,
        String note
) {
}
