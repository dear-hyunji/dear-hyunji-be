package com.dearhyunji.planner.proposal.repository;

/** 제안서 하나의 칸 수·가린 칸 수·검증 통과 칸 수·확인 필요 칸 수. */
public record SlotStats(long proposalId, long slotCount, long blindCount, long passCount, long checkCount) {

    public static SlotStats empty(long proposalId) {
        return new SlotStats(proposalId, 0, 0, 0, 0);
    }
}
