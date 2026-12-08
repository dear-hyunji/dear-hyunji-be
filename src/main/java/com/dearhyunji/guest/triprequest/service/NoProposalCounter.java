package com.dearhyunji.guest.triprequest.service;

import org.springframework.stereotype.Component;

import com.dearhyunji.guest.triprequest.service.port.TripRequestProposalCounter;

// Proposal 구현 전 임시 구현. 홍정현 구현이 들어오면 이 클래스는 지운다.
@Component
class NoProposalCounter implements TripRequestProposalCounter {

    @Override
    public long countProposals(long tripRequestId) {
        return 0;
    }
}
