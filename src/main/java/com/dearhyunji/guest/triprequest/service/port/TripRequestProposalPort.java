package com.dearhyunji.guest.triprequest.service.port;

import java.util.Collection;
import java.util.HashMap;
import java.util.List;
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

    /**
     * 의뢰서 수정 전: 임시저장을 지우고(권역 줄이 다시 만들어지므로) 내용을 돌려준다. 수정 뒤 {@link #restoreDrafts}에 넘긴다.
     * 기본 구현은 지우기만 한다.
     */
    default List<HeldDraft> holdDrafts(long tripRequestId) {
        discardDrafts(tripRequestId);
        return List.of();
    }

    /** 의뢰서 수정 뒤: 같은 권역이 남아 있으면 새 권역 줄에 임시저장을 다시 만든다. 새 권역 줄이 DB에 있어야 한다. */
    default void restoreDrafts(long tripRequestId, List<HeldDraft> drafts) {
    }
}
