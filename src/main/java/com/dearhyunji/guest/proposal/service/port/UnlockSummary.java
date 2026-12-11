package com.dearhyunji.guest.proposal.service.port;

/**
 * 여행자 한 명이 제안서 하나를 연 기록 요약.
 *
 * @param allUnlocked 전체 열기를 했는지
 * @param slotCount   칸 열기 횟수
 * @param slotPaid    칸 열기로 낸 도장 합. 전체 열기 차감(max(0, 전체가 - 이 값))과 같은 기준이다
 */
public record UnlockSummary(boolean allUnlocked, long slotCount, long slotPaid) {

    public static final UnlockSummary NONE = new UnlockSummary(false, 0, 0);

    public boolean anyUnlocked() {
        return allUnlocked || slotCount > 0;
    }

    /** 지금 전체 열기를 누르면 낼 도장. 전체를 열었으면 0. */
    public int fullPriceNow(int fullPrice) {
        return allUnlocked ? 0 : (int) Math.max(0, fullPrice - slotPaid);
    }
}
