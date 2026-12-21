package com.dearhyunji.guest.proposal.service.port;

import java.util.Collection;
import java.util.Map;

public interface ProposalCardReader {

    Map<Long, ProposalCard> getProposalCards(Collection<Long> proposalIds);
}
