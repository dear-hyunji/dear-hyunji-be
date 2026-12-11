package com.dearhyunji.guest.proposal.service.port;

import java.util.List;
import java.util.Map;

public interface ProposalCardReader {

    Map<Long, ProposalCard> getProposalCards(List<Long> proposalIds);
}
