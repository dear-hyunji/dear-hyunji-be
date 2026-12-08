package com.dearhyunji.guest.triprequest.service;

import org.springframework.stereotype.Component;

import com.dearhyunji.guest.triprequest.service.port.TripRequestProposalPort;

// Proposal 구현 전 임시 구현. 홍정현 구현이 들어오면 이 클래스는 지운다.
@Component
class EmptyTripRequestProposalPort implements TripRequestProposalPort {

    @Override
    public long countSubmitted(long tripRequestId) {
        return 0;
    }

    @Override
    public void discardDrafts(long tripRequestId) {
    }
}
