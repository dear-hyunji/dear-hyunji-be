package com.dearhyunji.guest.proposal.service.port;

import java.util.List;

public interface ProposalBlindSlotReader {

    List<Long> getBlindSlotIds(long proposalId);
}
