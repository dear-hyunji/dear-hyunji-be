package com.dearhyunji.guest.triprequest.dto;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;

import com.dearhyunji.guest.triprequest.domain.TripRequestStatus;

// 카드 필드 + 상세 전용 필드. autoCloseAt은 +09:00이 붙은 ISO-8601(ADR-0003).
public record TripRequestDetailResponse(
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
        long viewCount,
        List<String> excludedTransports,
        String notes,
        List<String> confirmedConditions,
        List<ClarificationResponse> clarifications,
        OffsetDateTime autoCloseAt,
        boolean editable) {
}
