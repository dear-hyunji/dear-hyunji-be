package com.dearhyunji.planner.proposal.domain;

/** 검증 결과의 근거. PUBLIC_DATA는 공공데이터 영업 확인, RULE은 플래너가 확인한 운영 정보, AI는 의미 검증. */
public enum BadgeSource {
    PUBLIC_DATA,
    AI,
    RULE
}
