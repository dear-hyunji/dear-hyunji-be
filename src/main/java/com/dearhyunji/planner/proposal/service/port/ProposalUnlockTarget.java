package com.dearhyunji.planner.proposal.service.port;

/**
 * @param plannerId         제안서를 쓴 플래너. 수수료율 스냅샷(getSubscriptionSnapshot)에 쓴다
 * @param fullPriceOriginal 전체 열기 원래 가격(도장)
 * @param firstUnlock       이번 호출로 SUBMITTED에서 LOCKED가 됐는지
 */
public record ProposalUnlockTarget(
        long proposalId,
        long plannerId,
        long tripRequestId,
        long tripRequestRegionId,
        int fullPriceOriginal,
        boolean firstUnlock
) {
}
