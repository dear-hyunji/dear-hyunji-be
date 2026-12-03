package com.dearhyunji.guest.triprequest.domain;

import com.dearhyunji.common.exception.ApiException;

// 화면·API는 한글 라벨, DB는 영문 코드. 라벨 문구가 바뀌어도 저장된 값은 안 바뀌게.
public enum TripPurpose {
    SIGHTSEEING("관광"),
    FANDOM("덕질"),
    SHOPPING("쇼핑"),
    FAMILY("효도"),
    HEALING("힐링"),
    DATE("데이트"),
    FOOD("먹거리"),
    HOCANCE("호캉스"),
    ACTIVITY("액티비티");

    private final String label;

    TripPurpose(String label) {
        this.label = label;
    }

    public String label() {
        return label;
    }

    public static TripPurpose fromLabel(String label) {
        for (TripPurpose purpose : values()) {
            if (purpose.label.equals(label)) {
                return purpose;
            }
        }
        throw new ApiException(TripRequestErrorCode.INVALID_PURPOSE);
    }
}
