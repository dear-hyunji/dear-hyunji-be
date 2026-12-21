package com.dearhyunji.guest.wallet.domain;

// 원장 거래 종류. 충전(CHARGE)·보너스(BONUS)는 증가, 열람(UNLOCK_*)은 차감, REVERSAL은 정정.
public enum LedgerKind {
    CHARGE,
    BONUS,
    UNLOCK_ALL,
    UNLOCK_SLOT,
    REVERSAL;

    public boolean isCredit() {
        return this == CHARGE || this == BONUS;
    }

    public boolean isSpend() {
        return this == UNLOCK_ALL || this == UNLOCK_SLOT;
    }
}
