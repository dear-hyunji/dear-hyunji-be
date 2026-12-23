package com.dearhyunji.guest.proposal.service.port;

import java.util.Collection;
import java.util.List;
import java.util.Map;

public interface UnlockReader {

    UnlockedSlots getUnlockedSlots(long guestProfileId, long proposalId);

    /** 쿼리 한 번. 연 기록이 없는 제안서도 빈 UnlockedSlots로 들어 있다. */
    Map<Long, UnlockedSlots> getUnlockedSlots(long guestProfileId, Collection<Long> proposalIds);

    Map<Long, Long> countUnlocks(List<Long> proposalIds);
}
