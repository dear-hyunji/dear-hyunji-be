package com.dearhyunji.guest.triprequest.dto;

import java.time.LocalDate;

// 권역 하나와 그 권역에 머무는 기간. regionId는 문자열(ADR-0003).
public record TripRegionInput(String regionId, LocalDate startDate, LocalDate endDate) {
}
