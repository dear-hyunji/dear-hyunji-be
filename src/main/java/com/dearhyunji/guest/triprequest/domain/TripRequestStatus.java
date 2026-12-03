package com.dearhyunji.guest.triprequest.domain;

// 의뢰서 상태는 권역이 여러 개여도 요청 전체에 하나(체크리스트 D6).
public enum TripRequestStatus {
    OPEN,
    CLOSED,
    TRAVELED,
    ENDED
}
