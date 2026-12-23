package com.dearhyunji.guest.wallet.domain;

// 원장 거래 종류. 충전(CHARGE)·보너스(BONUS)는 증가, 열람(UNLOCK_*)은 차감, REVERSAL은 정정.
public enum LedgerKind {
    CHARGE,
    BONUS,
    UNLOCK_ALL,
    UNLOCK_SLOT,
    /** 내 일정 동선 최적화. 일정당 무료 횟수를 넘긴 뒤 1번에 1도장. 현지 정산에는 들어가지 않는다. */
    ROUTE_OPTIMIZE,
    REVERSAL;

    public boolean isCredit() {
        return this == CHARGE || this == BONUS;
    }

    public boolean isSpend() {
        return this == UNLOCK_ALL || this == UNLOCK_SLOT || this == ROUTE_OPTIMIZE;
    }
}
