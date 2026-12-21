package com.dearhyunji.guest.triprequest.domain;

import com.dearhyunji.common.exception.ApiException;

// 이동수단도 목적과 같은 방식: 한글 라벨 ↔ 영문 코드.
// 규칙 검증(F-VER-01)에서 제안서 동선이 '안 탐' 수단을 쓰는지 이 코드로 비교한다.
public enum Transport {
    PUBLIC_TRANSIT("대중교통"),
    FLIGHT("비행기"),
    SHIP("배"),
    OWN_CAR("자차"),
    RENTAL_CAR("렌터카"),
    TAXI("택시"),
    WALK("도보"),
    BICYCLE("자전거");

    private final String label;

    Transport(String label) {
        this.label = label;
    }

    public String label() {
        return label;
    }

    public static Transport fromLabel(String label) {
        for (Transport transport : values()) {
            if (transport.label.equals(label)) {
                return transport;
            }
        }
        throw new ApiException(TripRequestErrorCode.INVALID_TRANSPORT);
    }
}
