package com.dearhyunji.guest.triprequest.service.port;

import java.util.Collection;
import java.util.HashMap;
import java.util.Map;

public interface TripRequestProposalPort {

    long countSubmitted(long tripRequestId);

    default Map<Long, Long> countSubmitted(Collection<Long> tripRequestIds) {
        Map<Long, Long> counts = new HashMap<>();
        for (Long tripRequestId : tripRequestIds) {
            counts.put(tripRequestId, countSubmitted(tripRequestId));
        }
        return counts;
    }

    default Map<Long, Long> countUnread(long guestProfileId, Collection<Long> tripRequestIds) {
        return Map.of();
    }

    void discardDrafts(long tripRequestId);
}
