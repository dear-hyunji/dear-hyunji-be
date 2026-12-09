package com.dearhyunji.guest.proposal.service.port;

import java.util.List;
import java.util.Map;

public interface UnlockReader {

    UnlockedSlots getUnlockedSlots(long guestProfileId, long proposalId);

    Map<Long, Long> countUnlocks(List<Long> proposalIds);
}
