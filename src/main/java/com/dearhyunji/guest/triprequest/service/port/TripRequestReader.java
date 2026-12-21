package com.dearhyunji.guest.triprequest.service.port;

import java.util.Optional;

public interface TripRequestReader {

    Optional<TripRequestView> findForProposal(long tripRequestId, long regionId);
}
