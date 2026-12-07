package com.dearhyunji.guest.triprequest.service.port;

public interface TripRequestProposalGate {

    ProposalEligibility canPropose(long tripRequestRegionId, long plannerId);

    ProposalTarget checkAndLockForProposalSubmission(long tripRequestRegionId, long plannerId);
}
