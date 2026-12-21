package com.dearhyunji.planner.settlement.domain;

/**
 * 수수료 계산. 1원 미만은 플래너에게 유리하게 버린다.
 * 되돌림(음수 매출)은 크기 기준으로 같은 방식으로 버려서, 원래 열람 수수료와 정확히 상쇄되게 한다
 * (음수에 floor를 쓰면 1원 더 커져 열람+되돌림 합계가 0이 되지 않는다).
 */
public final class SettlementFee {

    private static final long BPS_BASE = 10_000;

    private SettlementFee() {
    }

    public static long feeWon(long grossRevenueWon, int feeRateBps) {
        if (feeRateBps < 0 || feeRateBps > BPS_BASE) {
            throw new IllegalArgumentException("feeRateBps must be between 0 and 10000");
        }
        long magnitude = Math.multiplyExact(Math.abs(grossRevenueWon), feeRateBps) / BPS_BASE;
        return grossRevenueWon < 0 ? -magnitude : magnitude;
    }
}
