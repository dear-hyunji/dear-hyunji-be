package com.dearhyunji.guest.proposal.service;

import java.util.List;

import org.springframework.stereotype.Component;

import com.dearhyunji.guest.proposal.service.port.ProposalBlindSlotReader;

// Proposal 쪽 구현 전 임시 구현. 홍정현 구현이 들어오면 이 클래스는 지운다.
@Component
class NoProposalBlindSlotReader implements ProposalBlindSlotReader {

    @Override
    public List<Long> getBlindSlotIds(long proposalId) {
        return List.of();
    }
}
