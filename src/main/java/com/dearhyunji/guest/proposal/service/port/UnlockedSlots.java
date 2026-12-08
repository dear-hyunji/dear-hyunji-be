package com.dearhyunji.guest.proposal.service.port;

import java.util.Set;

public record UnlockedSlots(boolean allUnlocked, Set<Long> slotIds) {

    public UnlockedSlots {
        slotIds = Set.copyOf(slotIds);
    }

    public boolean isUnlocked(long slotId) {
        return allUnlocked || slotIds.contains(slotId);
    }
}
