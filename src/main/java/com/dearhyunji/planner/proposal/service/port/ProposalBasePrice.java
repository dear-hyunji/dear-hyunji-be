package com.dearhyunji.planner.proposal.service.port;

/**
 * @param fullPriceOriginal 전체 열기 원래 가격(도장). 제출 당시 값
 * @param slotId            요청한 칸 ID. 전체 열기 조회면 null
 * @param slotPrice         요청한 칸 가격(도장). 공개 칸은 0, 전체 열기 조회면 null
 * @param slotBlind         요청한 칸이 가린 칸인지. 공개 칸은 열 필요가 없다. 전체 열기 조회면 null
 */
public record ProposalBasePrice(
        long proposalId,
        int fullPriceOriginal,
        Long slotId,
        Integer slotPrice,
        Boolean slotBlind
) {
}
