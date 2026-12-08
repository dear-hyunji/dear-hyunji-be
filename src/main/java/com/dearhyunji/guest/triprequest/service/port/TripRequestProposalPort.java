package com.dearhyunji.guest.triprequest.service.port;

public interface TripRequestProposalPort {

    long countSubmitted(long tripRequestId);

    void discardDrafts(long tripRequestId);
}
