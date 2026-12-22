package com.dearhyunji.guest.proposal.service.port;

/** 열어 본 제안서 목록 카드용. regionId는 제안서 권역, placeCount는 제출본 칸 수, blindCount는 그중 가린 칸 수. */
public record ProposalCard(long regionId, int placeCount, int blindCount) {

    public ProposalCard(long regionId, int placeCount) {
        this(regionId, placeCount, 0);
    }
}
