package com.dearhyunji.guest.triprequest.dto;

import java.time.LocalDate;

// 의뢰서의 권역 한 줄. 화면은 group·travelZone 이름으로 보여주고 regionId로 필터를 건다.
public record TripRegionResponse(String regionId, String group, String travelZone,
        LocalDate startDate, LocalDate endDate) {
}
