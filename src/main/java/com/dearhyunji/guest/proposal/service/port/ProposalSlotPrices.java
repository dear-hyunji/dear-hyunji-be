package com.dearhyunji.guest.proposal.service.port;

import java.util.List;
import java.util.Optional;

public record ProposalSlotPrices(int fullPrice, List<BlindSlotPrice> blindSlots) {

    public ProposalSlotPrices {
        blindSlots = List.copyOf(blindSlots);
    }

    public Optional<BlindSlotPrice> find(long slotId) {
        return blindSlots.stream().filter(slot -> slot.slotId() == slotId).findFirst();
    }

    public record BlindSlotPrice(long slotId, int price) {
    }
}
