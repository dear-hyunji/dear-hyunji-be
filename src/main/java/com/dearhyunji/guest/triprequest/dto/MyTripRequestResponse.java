package com.dearhyunji.guest.triprequest.dto;

import java.time.LocalDate;
import java.util.List;

import com.dearhyunji.guest.triprequest.domain.TripRequestStatus;

// 내 의뢰서 목록 한 줄. 안 읽은·열람한 제안 수는 제안서·열람 기능이 생기면 채운다(지금은 0).
public record MyTripRequestResponse(
        String id,
        List<TripRegionResponse> regions,
        LocalDate startDate,
        LocalDate endDate,
        TripRequestStatus status,
        long proposalCount,
        long unreadCount,
        long unlockedCount) {
}
