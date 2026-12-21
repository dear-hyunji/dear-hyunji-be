package com.dearhyunji.planner.businessstatus.domain;

/** 인허가 영업상태를 매칭에 필요한 만큼만 묶은 값 (ADR-0006 3절). */
public enum BusinessLicenseStatus {
    OPEN,
    SUSPENDED,
    CLOSED,
    /** 취소·말소·만료·정지 등. 폐업과 같은 뜻인지 원천마다 달라 등록을 막지 않는다. */
    OTHER;

    /**
     * 원천 상태명(SALS_STTS_NM) 기준으로 묶는다. 실제 값: "영업/정상"(01), "폐업"(03).
     * 코드보다 이름이 업종 사이에 더 일정해 이름을 본다.
     */
    public static BusinessLicenseStatus fromSourceName(String name) {
        if (name == null || name.isBlank()) {
            return OTHER;
        }
        if (name.contains("폐업")) {
            return CLOSED;
        }
        if (name.contains("휴업")) {
            return SUSPENDED;
        }
        if (name.contains("영업") || name.contains("정상")) {
            return OPEN;
        }
        return OTHER;
    }
}
