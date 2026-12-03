package com.dearhyunji.guest.triprequest.domain;

import java.time.LocalDate;

import com.dearhyunji.common.exception.ApiException;

// 권역 하나에 머무는 구간. 플래너 피드·제안서가 이 단위로 붙는다.
public record TripLeg(long regionId, LocalDate startDate, LocalDate endDate) {

    public TripLeg {
        if (startDate == null || endDate == null || endDate.isBefore(startDate)) {
            throw new ApiException(TripRequestErrorCode.INVALID_DATES);
        }
    }

    // 앞 권역 마지막 날 = 뒤 권역 첫날은 허용: 그날이 이동하는 날이라서.
    // 그 경계 하루를 빼고 기간이 걸치면 겹침.
    boolean overlaps(TripLeg other) {
        return startDate.isBefore(other.endDate) && other.startDate.isBefore(endDate);
    }
}
