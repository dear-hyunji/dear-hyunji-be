package com.dearhyunji.planner.proposal.service.port;

/**
 * Unlock이 열람 금액을 계산할 때 쓰는 제안서 원래 가격(ADR-0002, backend-ai-project-context 8장).
 * Proposal은 원래 가격만 준다. 이미 연 칸 차감과 0도장 하한은 Unlock의 quoteUnlock이 계산한다.
 */
public interface ProposalPriceReader {

    /**
     * 제출된 제안서(SUBMITTED·LOCKED)의 전체 열기 원래 가격과, slotId가 있으면 그 칸 가격.
     * 임시저장만 있거나 없는 제안서, 그 제안서의 칸이 아닌 slotId면 404 NOT_FOUND.
     *
     * @param slotId 칸 하나 열기일 때 칸 ID, 전체 열기면 null
     */
    ProposalBasePrice getProposalBasePrice(long proposalId, Long slotId);
}
