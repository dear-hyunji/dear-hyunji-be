package com.dearhyunji.guest.triprequest.service.port;

import com.dearhyunji.guest.triprequest.domain.TripRequestStatus;

public record ProposalEligibility(
        boolean allowed,
        Reason reason,
        TripRequestStatus requestStatus
) {

    public enum Reason {
        ALLOWED,
        REQUEST_NOT_FOUND,
        REQUEST_CLOSED,
        OWN_REQUEST
    }

    public static ProposalEligibility allowed(TripRequestStatus status) {
        return new ProposalEligibility(true, Reason.ALLOWED, status);
    }

    public static ProposalEligibility denied(Reason reason, TripRequestStatus status) {
        return new ProposalEligibility(false, reason, status);
    }
}
