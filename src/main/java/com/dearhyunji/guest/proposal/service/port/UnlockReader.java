package com.dearhyunji.guest.proposal.service.port;

public interface UnlockReader {

    UnlockedSlots getUnlockedSlots(long guestProfileId, long proposalId);
}
