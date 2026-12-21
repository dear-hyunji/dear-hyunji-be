package com.dearhyunji.planner.subscription.domain;

/** 화면과 수수료에 쓰는 요금제. 수수료율은 bps(1/10000) 단위로, 열람 시점에 Unlock이 스냅샷으로 저장한다. */
public enum PlanType {
    BASIC(5_000),
    TRIAL(0),
    PREMIUM(0);

    private final int feeRateBps;

    PlanType(int feeRateBps) {
        this.feeRateBps = feeRateBps;
    }

    public int feeRateBps() {
        return feeRateBps;
    }
}
