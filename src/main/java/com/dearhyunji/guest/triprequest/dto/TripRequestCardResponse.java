package com.dearhyunji.guest.triprequest.dto;

import java.time.LocalDate;
import java.util.List;

import com.dearhyunji.guest.triprequest.domain.TripRequestStatus;

// 홈 피드 카드. startDate·endDate는 전체 기간(권역 기간 min~max), 권역별 기간은 regions에.
public record TripRequestCardResponse(
        String id,
        List<TripRegionResponse> regions,
        LocalDate startDate,
        LocalDate endDate,
        int women,
        int men,
        int budgetPerPersonWon,
        List<String> purposes,
        List<String> tags,
        TripRequestStatus status,
        long proposalCount,
        long viewCount) {
}
