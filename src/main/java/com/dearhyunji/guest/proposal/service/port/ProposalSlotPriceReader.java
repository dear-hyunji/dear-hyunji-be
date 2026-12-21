package com.dearhyunji.guest.proposal.service.port;

public interface ProposalSlotPriceReader {

    ProposalSlotPrices getSlotPrices(long proposalId);
}
