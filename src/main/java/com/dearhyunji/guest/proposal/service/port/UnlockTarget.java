package com.dearhyunji.guest.proposal.service.port;

import java.util.List;

public record UnlockTarget(
        long proposalId,
        long tripRequestId,
        long plannerId,
        long fullPriceOriginal,
        List<BlindSlot> blindSlots
) {

    public UnlockTarget {
        blindSlots = List.copyOf(blindSlots);
    }

    public List<Long> blindSlotIds() {
        return blindSlots.stream().map(BlindSlot::slotId).toList();
    }

    public record BlindSlot(long slotId, long price) {
    }
}
