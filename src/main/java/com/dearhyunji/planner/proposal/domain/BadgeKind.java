package com.dearhyunji.planner.proposal.domain;

/** 제출 때 칸에 남기는 검증 결과. 제출은 위반이 없어야 되므로 저장되는 값은 PASS·CHECK다. */
public enum BadgeKind {
    PASS,
    CHECK
}
